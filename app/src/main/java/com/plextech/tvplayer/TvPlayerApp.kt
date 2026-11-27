package com.plextech.tvplayer

import android.app.Application
import com.plextech.tvplayer.data.api.XtreamAuthService
import com.plextech.tvplayer.data.api.XtreamCatalogService
import com.plextech.tvplayer.data.local.AppDatabase
import com.plextech.tvplayer.data.repository.CatalogRepository
import com.plextech.tvplayer.data.repository.PlaylistRepository
import com.plextech.tvplayer.util.DeviceIdentityManager
import com.plextech.tvplayer.util.ParentalControlManager

/**
 * Application entry point and lightweight service container for Plexo.
 */
class TvPlayerApp : Application() {

    val deviceIdentityManager: DeviceIdentityManager by lazy {
        DeviceIdentityManager(this)
    }

    val parentalControlManager: ParentalControlManager by lazy {
        ParentalControlManager(this)
    }

    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepository(this)
    }

    val xtreamAuthService: XtreamAuthService by lazy {
        XtreamAuthService()
    }

    val appDatabase: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val xtreamCatalogService: XtreamCatalogService by lazy {
        XtreamCatalogService()
    }

    val catalogRepository: CatalogRepository by lazy {
        CatalogRepository(
            catalogDao = appDatabase.catalogDao(),
            catalogService = xtreamCatalogService
        )
    }
}
