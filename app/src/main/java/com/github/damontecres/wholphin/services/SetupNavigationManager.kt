package com.github.damontecres.wholphin.services

import androidx.compose.runtime.mutableStateListOf
import androidx.navigation3.runtime.NavKey
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.model.JellyfinServer
import kotlinx.serialization.Serializable
import org.acra.ACRA
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages navigating for setup
 */
@Singleton
class SetupNavigationManager
    @Inject
    constructor(
        private val navigationManager: NavigationManager,
    ) {
        var backStack: MutableList<SetupDestination> = mutableStateListOf(SetupDestination.Loading)

        /**
         * Go to the specified [SetupDestination], replacing the whole setup history.
         */
        fun navigateTo(destination: SetupDestination) {
            backStack.clear()
            backStack.add(destination)
            log()
        }

        /**
         * Open [destination] on top of what is already showing, so Back returns to it.
         *
         * The profile capsule opens the account switcher from inside the app; pushing it above
         * the running app means Back closes the picker and returns to the page the viewer was
         * on. Replacing the stack instead popped the only entry and left the app on a blank
         * setup screen (or dropped out to the television launcher).
         */
        fun push(destination: SetupDestination) {
            if (backStack.lastOrNull() != destination) {
                backStack.add(destination)
            }
            log()
        }

        private fun log() {
            val dest = backStack.lastOrNull().toString()
            Timber.i("Current setup destination: %s", dest)
            ACRA.errorReporter.putCustomData("setupDestination", dest)
        }
    }

@Serializable
sealed interface SetupDestination : NavKey {
    @Serializable
    data object Loading : SetupDestination

    @Serializable
    data object ServerList : SetupDestination

    @Serializable
    data class UserList(
        val server: JellyfinServer,
    ) : SetupDestination

    @Serializable
    data class AppContent(
        val current: CurrentUser,
    ) : SetupDestination
}
