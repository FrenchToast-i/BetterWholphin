package com.github.damontecres.wholphin.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.damontecres.wholphin.mobile.ui.MobileTheme
import com.github.damontecres.wholphin.mobile.ui.SignInScreen
import com.github.damontecres.wholphin.mobile.ui.SignedInContent
import timber.log.Timber

class MainActivity : ComponentActivity() {
    private val localNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            Timber.i("ACCESS_LOCAL_NETWORK granted=%s", granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestLocalNetworkPermissionIfNeeded()
        val container = (application as MobileApplication).container
        setContent {
            val state by container.state.collectAsState()
            MobileTheme {
                when {
                    !state.bootstrapped -> {
                        Box(Modifier.fillMaxSize().background(Color.Black))
                    }

                    !state.signedIn -> {
                        SignInScreen(container = container, state = state)
                    }

                    else -> {
                        SignedInContent(container = container, state = state)
                    }
                }
            }
        }
    }

    /**
     * Android 16+ asks for local network access at runtime. Without it, every request to a
     * Jellyfin server on the LAN fails or times out, so ask before the first request is made.
     */
    private fun requestLocalNetworkPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return
        val granted =
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            localNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}
