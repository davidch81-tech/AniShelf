package dev.davidhua.anishelf

import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BadParcelableException
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.ui.LibraryViewModel
import dev.davidhua.anishelf.ui.RepairDialogs
import dev.davidhua.anishelf.ui.theme.AniShelfTheme

/** Receives a backup from a file manager whose files may be missing from the system picker. */
class BackupShareActivity : ComponentActivity() {
    private val library: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = sharedBackupUri()
        if (uri == null) {
            Toast.makeText(this, "请从文件管理器分享一个可读取的 AniShelf 备份文件", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val container = (application as AniShelfApp).container
        setContent {
            val mode by container.theme.mode.collectAsStateWithLifecycle()
            val accent by container.theme.accent.collectAsStateWithLifecycle()
            val busy by library.busy.collectAsStateWithLifecycle()
            val result by library.importResult.collectAsStateWithLifecycle()
            val plan by library.repairPlan.collectAsStateWithLifecycle()
            val importing = result == null && busy != null

            AniShelfTheme(mode = mode, accentIndex = accent) {
                Surface(Modifier.fillMaxSize()) {
                    val preview = plan
                    if (preview != null) RepairDialogs(library, preview, importing)
                    else AlertDialog(
                        onDismissRequest = { if (!importing) finish() },
                        title = { Text(stringResource(R.string.share_backup_title)) },
                        text = {
                            Text(result ?: busy ?: "导入会合并资料库，并更新备份中已有的条目。")
                        },
                        confirmButton = {
                            when {
                                result != null -> TextButton(onClick = { finish() }) { Text("完成") }
                                !importing -> TextButton(onClick = { library.importLibrary(uri) }) { Text("导入") }
                            }
                        },
                        dismissButton = {
                            if (result == null && !importing) TextButton(onClick = { finish() }) { Text("取消") }
                        },
                        properties = DialogProperties(dismissOnClickOutside = false),
                    )
                }
            }
        }
    }

    private fun sharedBackupUri(): Uri? {
        if (intent.action != Intent.ACTION_SEND) return null
        val uri = try {
            val clip = intent.clipData
            if (clip != null && clip.itemCount > 1) return null
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: clip?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.uri
        } catch (_: BadParcelableException) {
            return null
        }
        if (uri?.scheme != ContentResolver.SCHEME_CONTENT) return null
        // Require a grant from the sender even if AniShelf itself can read the provider.
        val permission = checkUriPermission(
            uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        return uri.takeIf { permission == PackageManager.PERMISSION_GRANTED }
    }
}
