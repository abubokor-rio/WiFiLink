package com.wifilink.app

import android.app.Application

/**
 * Theme is applied per-Activity before super.onCreate(), so there is nothing
 * global to restore here. Keeping the Application class avoids the old
 * setDefaultNightMode() path entirely.
 */
class LinkApp : Application()
