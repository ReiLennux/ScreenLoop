package org.screenloop.controller.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.screenloop.controller.data.NsdDiscoveryManager
import org.screenloop.controller.data.ScreenRepository
import org.screenloop.controller.data.TvApiClient
import javax.inject.Singleton

/**
 * Contenedor de dependencias de ScreenLoop Control.
 *
 * Hilt crea los objetos de `data/` como singletons de la aplicación y los reparte
 * entre el ViewModel, el worker de subida y cualquier otro punto de inyección.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideScreenRepository(@ApplicationContext context: Context): ScreenRepository =
        ScreenRepository(context.filesDir)

    @Provides
    @Singleton
    fun provideTvApiClient(): TvApiClient = TvApiClient()

    @Provides
    @Singleton
    fun provideNsdDiscoveryManager(@ApplicationContext context: Context): NsdDiscoveryManager =
        NsdDiscoveryManager(context)
}
