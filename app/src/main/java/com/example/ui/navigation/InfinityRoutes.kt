package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface InfinityRoute {
    @Serializable
    data object Splash : InfinityRoute

    @Serializable
    data object ChooseDistro : InfinityRoute

    @Serializable
    data class InstallingLinux(val selectedDistros: List<String>) : InfinityRoute

    @Serializable
    data class InstallationComplete(val selectedDistros: List<String>) : InfinityRoute

    @Serializable
    data object Home : InfinityRoute

    @Serializable
    data object Terminal : InfinityRoute

    @Serializable
    data object Distributions : InfinityRoute

    @Serializable
    data object PackageManager : InfinityRoute

    @Serializable
    data object FileManager : InfinityRoute

    @Serializable
    data object Sessions : InfinityRoute

    @Serializable
    data object Settings : InfinityRoute
}
