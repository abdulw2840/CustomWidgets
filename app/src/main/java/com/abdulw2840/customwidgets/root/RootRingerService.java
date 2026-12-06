package com.abdulw2840.customwidgets.root;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.IBinder;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import com.topjohnwu.superuser.ipc.RootService;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.lang.reflect.Method;
import org.chickenhook.restrictionbypass.RestrictionBypass;

/**
 * UID-0 RootService providing privileged capabilities for CustomWidgets:
 * 1) AudioManager / IAudioService#setRingerModeInternal (Silent without DND)
 * 2) Safe junk/cache cleanup + background process trim + VM drop_caches
 */
public class RootRingerService extends RootService {

    public static final String KEY_FREED_CACHE_BYTES = "freed_cache_bytes";
    public static final String KEY_FREED_RAM_KB = "freed_ram_kb";
    public static final String KEY_RAM_TOTAL_KB = "ram_total_kb";
    public static final String KEY_RAM_AVAIL_AFTER_KB = "ram_avail_after_kb";
    public static final String KEY_KILLED_PROCESSES = "killed_processes";

    @Override
    public IBinder onBind(@NonNull Intent intent) {
        return new BinderImpl(this);
    }

    private static final class BinderImpl extends IRootRingerService.Stub {
        private final Context mContext;

        BinderImpl(Context context) {
            mContext = context;
        }

        private static Method findMethod(
                Class<?> targetClass, String name, Class<?>... parameterTypes) {
            try {
                return targetClass.getMethod(name, parameterTypes);
            } catch (Throwable ignored) {
            }
            try {
                Method method =
                        RestrictionBypass.getDeclaredMethod(targetClass, name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (Throwable ignored) {
            }
            return null;
        }

        @Override
        public boolean setRingerModeInternal(int mode) {
            try {
                AudioManager audioManager =
                        ContextCompat.getSystemService(mContext, AudioManager.class);
                if (audioManager != null) {
                    Method setInternal =
                            findMethod(AudioManager.class, "setRingerModeInternal", int.class);
                    if (setInternal != null) {
                        setInternal.invoke(audioManager, mode);
                        if (audioManager.getRingerMode() == mode) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                Class<?> smClass = Class.forName("android.os.ServiceManager");
                Method getService = findMethod(smClass, "getService", String.class);
                IBinder audioBinder = getService != null
                        ? (IBinder) getService.invoke(null, Context.AUDIO_SERVICE)
                        : null;
                if (audioBinder != null) {
                    Class<?> stubClass = Class.forName("android.media.IAudioService$Stub");
                    Method asInterface = findMethod(stubClass, "asInterface", IBinder.class);
                    Object audioService = asInterface != null
                            ? asInterface.invoke(null, audioBinder)
                            : null;
                    Method setInternal = audioService != null
                            ? findMethod(
                                    audioService.getClass(),
                                    "setRingerModeInternal",
                                    int.class,
                                    String.class)
                            : null;
                    if (setInternal != null) {
                        String[] callers = {
                            "android", "com.android.shell", mContext.getPackageName(),
                        };
                        for (String caller : callers) {
                            try {
                                setInternal.invoke(audioService, mode, caller);
                                AudioManager am =
                                        ContextCompat.getSystemService(
                                                mContext, AudioManager.class);
                                if (am == null || am.getRingerMode() == mode) {
                                    return true;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return false;
        }

        @Override
        public Bundle cleanJunkAndBoost() {
            long[] memBefore = readMemInfoKb();
            long freedCacheBytes = 0L;
            int killedCount = 0;

            // 1. Safe system package cache trim
            runShellCmd("pm trim-caches 999999999999");

            // 2. Clean app & external cache directories without touching databases/prefs/auth
            String ownPkg = mContext.getPackageName();
            freedCacheBytes += cleanAppCachesInRoot(new File("/data/user/0"), ownPkg);
            freedCacheBytes += cleanAppCachesInRoot(new File("/data/user_de/0"), ownPkg);
            freedCacheBytes += cleanAppCachesInRoot(new File("/sdcard/Android/data"), ownPkg);
            freedCacheBytes += deleteChildrenSafe(new File("/data/tombstones"));
            freedCacheBytes += deleteChildrenSafe(new File("/data/anr"));

            // 3. Kill cached background processes cleanly & drop kernel caches
            killedCount += countAndKillBackground();
            try {
                Runtime.getRuntime().exec(new String[] {"sh", "-c", "sync"}).waitFor();
            } catch (Throwable ignored) {
            }
            writeProcDropCaches();

            long[] memAfter = readMemInfoKb();
            long freedRamKb = Math.max(0L, memAfter[1] - memBefore[1]);

            Bundle result = new Bundle();
            result.putLong(KEY_FREED_CACHE_BYTES, freedCacheBytes);
            result.putLong(KEY_FREED_RAM_KB, freedRamKb);
            result.putLong(KEY_RAM_TOTAL_KB, memAfter[0]);
            result.putLong(KEY_RAM_AVAIL_AFTER_KB, memAfter[1]);
            result.putInt(KEY_KILLED_PROCESSES, killedCount);
            return result;
        }

        private int countAndKillBackground() {
            int before = countBackgroundProcs();
            runShellCmd("am kill-all");
            int after = countBackgroundProcs();
            return Math.max(0, before - after);
        }

        private int countBackgroundProcs() {
            int count = 0;
            try {
                Process p = Runtime.getRuntime().exec(new String[] {"ps", "-A", "-o", "NAME"});
                try (BufferedReader br = new BufferedReader(
                        new java.io.InputStreamReader(p.getInputStream()))) {
                    while (br.readLine() != null) count++;
                }
                p.waitFor();
            } catch (Throwable ignored) {
            }
            return count;
        }

        private void runShellCmd(String cmd) {
            try {
                Process p = Runtime.getRuntime().exec(new String[] {"sh", "-c", cmd});
                p.waitFor();
            } catch (Throwable ignored) {
            }
        }

        private void writeProcDropCaches() {
            try (FileOutputStream fos = new FileOutputStream("/proc/sys/vm/drop_caches")) {
                fos.write('3');
                fos.flush();
            } catch (Throwable ignored) {
            }
        }

        private long cleanAppCachesInRoot(File baseDir, String ownPkg) {
            if (!baseDir.isDirectory()) return 0L;
            File[] pkgs = baseDir.listFiles();
            if (pkgs == null) return 0L;
            long freed = 0L;
            for (File pkgDir : pkgs) {
                String name = pkgDir.getName();
                if (name.equals(ownPkg)
                        || name.startsWith("ai.antigem")
                        || name.startsWith("me.weishu")
                        || name.startsWith("com.topjohnwu")) {
                    continue;
                }
                freed += deleteChildrenSafe(new File(pkgDir, "cache"));
                freed += deleteChildrenSafe(new File(pkgDir, "code_cache"));
            }
            return freed;
        }

        private long deleteChildrenSafe(File dir) {
            if (dir == null || !dir.isDirectory()) return 0L;
            File[] children = dir.listFiles();
            if (children == null) return 0L;
            long freed = 0L;
            long cutoff = System.currentTimeMillis() - 15_000L;
            for (File child : children) {
                String n = child.getName();
                if (".nomedia".equals(n)) continue;
                if (child.isDirectory()) {
                    freed += deleteDirRecursive(child, cutoff);
                } else if (child.lastModified() <= cutoff) {
                    long len = child.length();
                    if (child.delete()) freed += len;
                }
            }
            return freed;
        }

        private long deleteDirRecursive(File dir, long cutoff) {
            File[] files = dir.listFiles();
            long freed = 0L;
            if (files != null) {
                for (File f : files) {
                    if (f.isDirectory()) {
                        freed += deleteDirRecursive(f, cutoff);
                    } else if (f.lastModified() <= cutoff) {
                        long len = f.length();
                        if (f.delete()) freed += len;
                    }
                }
            }
            dir.delete();
            return freed;
        }

        private long[] readMemInfoKb() {
            long total = 0L;
            long avail = 0L;
            try (BufferedReader br = new BufferedReader(new FileReader("/proc/meminfo"))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("MemTotal:")) {
                        total = parseKb(line);
                    } else if (line.startsWith("MemAvailable:")) {
                        avail = parseKb(line);
                    }
                    if (total > 0 && avail > 0) break;
                }
            } catch (Throwable ignored) {
            }
            return new long[] {total, avail};
        }

        private long parseKb(String line) {
            String digits = line.replaceAll("[^0-9]", "");
            if (digits.isEmpty()) return 0L;
            try {
                return Long.parseLong(digits);
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
    }
}
