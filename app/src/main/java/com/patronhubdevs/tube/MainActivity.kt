package com.patronhubdevs.tube

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.patronhubdevs.tube.data.auth.AuthTrace
import com.patronhubdevs.tube.data.auth.ConsentRequest
import com.patronhubdevs.tube.data.auth.complete
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.LocalPip
import com.patronhubdevs.tube.ui.PipController
import com.patronhubdevs.tube.ui.nav.TubeApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val container get() = (application as TubeApplication).container
    private val pip = PipController()

    /** Video ID from a "Share to PatronHubDevs Tube" intent, consumed by the nav host. */
    private val sharedVideoId = MutableStateFlow<String?>(null)

    private var pendingConsent: ConsentRequest? = null
    private val consentLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        AuthTrace.log("consent activity result received: resultCode=${result.resultCode} hasData=${result.data != null}")
        pendingConsent?.complete(if (result.resultCode == RESULT_OK) result.data else null)
        pendingConsent = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pip.enterNow = ::enterPipIfEligible
        if (savedInstanceState == null) handleShareIntent(intent)

        // Google's YouTube consent screen (incremental authorization) is launched here on request.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.authorizer.consentRequests.collect { request ->
                    pendingConsent?.complete(null)
                    pendingConsent = request
                    AuthTrace.log("consent resolution launched")
                    consentLauncher.launch(IntentSenderRequest.Builder(request.pendingIntent).build())
                }
            }
        }

        setContent {
            CompositionLocalProvider(LocalAppContainer provides container, LocalPip provides pip) {
                TubeApp(sharedVideoId = sharedVideoId)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    /** Untrusted input from other apps: only text/plain, length-bounded, parsed by rust/tube-core. */
    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.take(4096) ?: return
        val id = container.engine.extractVideoId(text)
        if (id != null) sharedVideoId.value = id
        else Toast.makeText(this, "No YouTube video link found in the shared text.", Toast.LENGTH_SHORT).show()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enterPipIfEligible()
    }

    private fun enterPipIfEligible() {
        if (!pip.eligible || isInPictureInPictureMode) return
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip.inPip.value = isInPictureInPictureMode
    }
}
