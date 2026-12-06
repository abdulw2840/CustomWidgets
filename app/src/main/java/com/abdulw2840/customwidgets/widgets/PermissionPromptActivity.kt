package com.abdulw2840.customwidgets.widgets

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.root.RootRingerManager
import com.abdulw2840.customwidgets.widgets.boost.BoostActionReceiver
import com.abdulw2840.customwidgets.widgets.boost.BaseBoostWidgetProvider
import com.abdulw2840.customwidgets.widgets.ringer.BaseRingerModeWidgetProvider
import com.abdulw2840.customwidgets.widgets.ringer.RingerModeController
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Translucent Material 3 permission dialog shown when non-root users tap a widget action
 * requiring DND Policy Access (Ringer Silent) or Usage Access / Storage Cleaner (Boost).
 */
class PermissionPromptActivity : AppCompatActivity() {

    private var mode: String = MODE_RINGER_DND
    private var launchedSettings = false
    private val uiJob = Job()
    private val uiScope = CoroutineScope(uiJob + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_RINGER_DND

        setContentView(R.layout.activity_permission_prompt)

        val tvTitle = findViewById<TextView>(R.id.tv_perm_title)
        val tvBody = findViewById<TextView>(R.id.tv_perm_body)
        val btnPrimary = findViewById<MaterialButton>(R.id.btn_perm_primary)
        val btnSecondary = findViewById<MaterialButton>(R.id.btn_perm_secondary)
        val btnRoot = findViewById<MaterialButton>(R.id.btn_perm_root)
        val btnDismiss = findViewById<MaterialButton>(R.id.btn_perm_dismiss)

        if (mode == MODE_RINGER_DND) {
            // If root or DND already available, execute Silent + animation immediately without UI flash.
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.isNotificationPolicyAccessGranted == true || WidgetPrefs.wasRootKnownGranted(this)) {
                applySilentAndFinish()
                return
            }

            tvTitle.setText(R.string.perm_ringer_title)
            tvBody.setText(R.string.perm_ringer_body)
            btnPrimary.setText(R.string.perm_ringer_allow_dnd)
            btnPrimary.setOnClickListener {
                launchedSettings = true
                runCatching {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }.onFailure {
                    Toast.makeText(this, R.string.perm_settings_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
            btnSecondary.visibility = View.GONE
            btnRoot.setText(R.string.perm_try_root)
            btnRoot.setOnClickListener {
                uiScope.launch {
                    val ok = RootRingerManager.get(this@PermissionPromptActivity).requestOrCheckRoot()
                    if (ok) {
                        applySilentAndFinish()
                    } else {
                        Toast.makeText(this@PermissionPromptActivity, R.string.perm_root_denied, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            btnDismiss.setText(android.R.string.cancel)
            btnDismiss.setOnClickListener { finish() }
        } else {
            tvTitle.setText(R.string.perm_boost_title)
            tvBody.setText(R.string.perm_boost_body)
            btnPrimary.setText(R.string.perm_boost_grant_usage)
            btnPrimary.setOnClickListener {
                launchedSettings = true
                runCatching {
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }.onFailure {
                    Toast.makeText(this, R.string.perm_settings_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
            btnSecondary.visibility = View.VISIBLE
            btnSecondary.setText(R.string.perm_boost_storage_cleaner)
            btnSecondary.setOnClickListener {
                val manageStorage = Intent(StorageManager.ACTION_MANAGE_STORAGE)
                val fallbackStorage = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                val target = if (manageStorage.resolveActivity(packageManager) != null) {
                    manageStorage
                } else {
                    fallbackStorage
                }
                runCatching { startActivity(target) }
                finish()
            }
            btnRoot.setText(R.string.perm_try_root)
            btnRoot.setOnClickListener {
                uiScope.launch {
                    val ok = RootRingerManager.get(this@PermissionPromptActivity).requestOrCheckRoot()
                    if (ok) {
                        WidgetPrefs.setBoostNonRootPromptDismissed(this@PermissionPromptActivity, false)
                        sendBroadcast(
                            Intent(this@PermissionPromptActivity, BoostActionReceiver::class.java).apply {
                                action = BaseBoostWidgetProvider.ACTION_RUN_BOOST
                            },
                        )
                        finish()
                    } else {
                        Toast.makeText(this@PermissionPromptActivity, R.string.perm_root_denied, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            btnDismiss.setText(R.string.perm_boost_basic_only)
            btnDismiss.setOnClickListener {
                WidgetPrefs.setBoostNonRootPromptDismissed(this, true)
                sendBroadcast(
                    Intent(this, BoostActionReceiver::class.java).apply {
                        action = BaseBoostWidgetProvider.ACTION_RUN_BOOST
                    },
                )
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!launchedSettings) return
        launchedSettings = false

        if (mode == MODE_RINGER_DND) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.isNotificationPolicyAccessGranted == true) {
                applySilentAndFinish()
            }
        } else if (hasUsageStatsPermission(this)) {
            sendBroadcast(
                Intent(this, BoostActionReceiver::class.java).apply {
                    action = BaseBoostWidgetProvider.ACTION_RUN_BOOST
                },
            )
            finish()
        }
    }

    private fun applySilentAndFinish() {
        BaseRingerModeWidgetProvider.updateAllActive(this)
        RingerModeController.applyWithAnimation(
            context = this,
            targetIndex = RingerModeController.INDEX_SILENT,
        )
        finish()
    }

    override fun onDestroy() {
        uiJob.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "perm_mode"
        const val MODE_RINGER_DND = "ringer_dnd"
        const val MODE_BOOST_ACCESS = "boost_access"

        fun createIntent(context: Context, mode: String): Intent {
            return Intent(context, PermissionPromptActivity::class.java).apply {
                putExtra(EXTRA_MODE, mode)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }

        fun hasUsageStatsPermission(context: Context): Boolean {
            val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
            return mode == AppOpsManager.MODE_ALLOWED
        }
    }
}
