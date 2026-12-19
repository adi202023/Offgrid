package com.novarise.offgridstudio.ui

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController

/**
 * Back, from the screen that is showing. A second tap while a screen slides away must not also pop the
 * home page, which left an empty screen.
 */
fun NavHostController.back(): Boolean {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != true) return false
    if (previousBackStackEntry == null) return false
    return popBackStack()
}
