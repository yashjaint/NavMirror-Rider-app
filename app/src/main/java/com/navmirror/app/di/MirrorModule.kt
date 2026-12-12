package com.navmirror.app.di

import com.navmirror.app.data.mirror.DisplayDiscoveryBridge
import com.navmirror.app.data.mirror.NsdDisplayDiscovery
import com.navmirror.app.data.mirror.WebSocketMirrorTransport
import com.navmirror.domain.mirror.MirrorProtocolCodec
import com.navmirror.domain.repository.MirrorTransport
import com.navmirror.domain.repository.NavigationRepository
import com.navmirror.domain.usecase.DisconnectDisplayUseCase
import com.navmirror.domain.usecase.MirrorSessionCoordinator
import com.navmirror.domain.usecase.StartMirroredNavigationUseCase
import com.navmirror.domain.usecase.StopMirroredNavigationUseCase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** Hilt bindings for the mirroring transport, protocol codec, and pure-Kotlin UseCases. */
@Module
@InstallIn(SingletonComponent::class)
abstract class MirrorModule {

    @Binds
    @Singleton
    abstract fun bindDisplayDiscoveryBridge(
        impl: NsdDisplayDiscovery,
    ): DisplayDiscoveryBridge

    @Binds
    @Singleton
    abstract fun bindMirrorTransport(
        impl: WebSocketMirrorTransport,
    ): MirrorTransport

    companion object {

        @Provides
        @Singleton
        @ApplicationScope
        fun provideApplicationScope(): CoroutineScope =
            CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Provides
        @Singleton
        fun provideMirrorProtocolCodec(json: Json): MirrorProtocolCodec =
            MirrorProtocolCodec(json)

        @Provides
        @Singleton
        fun provideMirrorSessionCoordinator(
            navigationRepository: NavigationRepository,
            mirrorTransport: MirrorTransport,
            @ApplicationScope scope: CoroutineScope,
        ): MirrorSessionCoordinator = MirrorSessionCoordinator(
            navigationRepository = navigationRepository,
            mirrorTransport = mirrorTransport,
        ).apply {
            start(scope)
        }

        @Provides
        fun provideStartMirroredNavigationUseCase(
            navigationRepository: NavigationRepository,
        ): StartMirroredNavigationUseCase = StartMirroredNavigationUseCase(navigationRepository)

        @Provides
        fun provideStopMirroredNavigationUseCase(
            navigationRepository: NavigationRepository,
        ): StopMirroredNavigationUseCase = StopMirroredNavigationUseCase(navigationRepository)

        @Provides
        fun provideDisconnectDisplayUseCase(
            mirrorTransport: MirrorTransport,
        ): DisconnectDisplayUseCase = DisconnectDisplayUseCase(mirrorTransport)
    }
}
