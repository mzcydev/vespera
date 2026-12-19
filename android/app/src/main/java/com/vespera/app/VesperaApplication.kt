package com.vespera.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory

class VesperaApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { ApiClient.okHttpClient }
            .crossfade(true)
            .build()
}
