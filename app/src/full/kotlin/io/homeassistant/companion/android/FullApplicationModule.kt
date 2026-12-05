package io.homeassistant.companion.android

import com.google.firebase.messaging.FirebaseMessaging
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.homeassistant.companion.android.common.util.MessagingToken
import io.homeassistant.companion.android.common.util.MessagingTokenProvider
import io.homeassistant.companion.android.util.PlayServicesAvailability
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await
import timber.log.Timber

@Module
@InstallIn(SingletonComponent::class)
object FullApplicationModule {

    @Provides
    @Singleton
    fun provideMessagingTokenProvider(): MessagingTokenProvider {
        return MessagingTokenProvider {
            return@MessagingTokenProvider MessagingToken(
                try {
                    FirebaseMessaging.getInstance().token.await()
                } catch (t: Throwable) {
                    // Also catch Throwable: on GMS-less devices Firebase can fail with an Error.
                    Timber.w(t, "Issue getting token")
                    ""
                },
            )
        }
    }

    @Provides
    @Singleton
    internal fun providesPlayServicesAvailability(): PlayServicesAvailability {
        // CN fork: upstream shows a "Google Play services are unavailable, use the minimal
        // version" notice when this flag is true. The flag has no other consumer, and GMS-less
        // devices (e.g. Huawei phones running HarmonyOS) are the target audience of this build,
        // so keep the full flavor quiet instead of nagging on every launch.
        return PlayServicesAvailability { false }
    }
}
