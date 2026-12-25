package com.github.damontecres.wholphin.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
}
