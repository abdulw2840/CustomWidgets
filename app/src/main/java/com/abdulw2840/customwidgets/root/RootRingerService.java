package com.abdulw2840.customwidgets.root;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.IBinder;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import com.topjohnwu.superuser.ipc.RootService;
import java.lang.reflect.Method;
import org.chickenhook.restrictionbypass.RestrictionBypass;

/**
 * UID-0 RootService that calls AudioManager / IAudioService#setRingerModeInternal
 * so Silent mode activates without triggering Do Not Disturb (zen_mode).
 */
public class RootRingerService extends RootService {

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
    }
}
