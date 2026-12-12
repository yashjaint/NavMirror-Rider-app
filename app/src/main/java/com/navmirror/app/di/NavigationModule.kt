package com.navmirror.app.di

import com.navmirror.app.data.navigation.GoogleNavigationRepository
import com.navmirror.app.data.navigation.NavigationTelemetrySink
import com.navmirror.app.data.navigation.NavigatorSessionBinder
import com.navmirror.app.data.places.GooglePlacesRepository
import com.navmirror.domain.repository.NavigationRepository
import com.navmirror.domain.repository.PlaceSearchRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt bindings connecting domain repository ports to Google Navigation & Places implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class NavigationModule {

    @Binds
    @Singleton
    abstract fun bindNavigationRepository(
        impl: GoogleNavigationRepository,
    ): NavigationRepository

    @Binds
    @Singleton
    abstract fun bindNavigationTelemetrySink(
        impl: GoogleNavigationRepository,
    ): NavigationTelemetrySink

    @Binds
    @Singleton
    abstract fun bindNavigatorSessionBinder(
        impl: GoogleNavigationRepository,
    ): NavigatorSessionBinder

    @Binds
    @Singleton
    abstract fun bindPlaceSearchRepository(
        impl: GooglePlacesRepository,
    ): PlaceSearchRepository
}
