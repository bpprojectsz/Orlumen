package com.zdmgold.orlumen.platform.monetization

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.zdmgold.orlumen.core.ads.AdActionCoordinator
import com.zdmgold.orlumen.core.ads.AdPacingStore
import com.zdmgold.orlumen.core.ads.AdShower
import com.zdmgold.orlumen.core.datastore.PreferencesRepository
import com.zdmgold.orlumen.core.model.AdMoment
import com.zdmgold.orlumen.core.model.AdPacingState
import com.zdmgold.orlumen.core.repository.ConsentRepository
import com.zdmgold.orlumen.core.repository.EntitlementRepository
import com.zdmgold.orlumen.core.repository.adsAllowed
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Connects the ad rule to the real ads SDK, the saved state and the screen that is in front. */
@Singleton
class AdActionTracker @Inject constructor(
    private val adAdapter: AdAdapter,
    private val preferencesRepository: PreferencesRepository,
    entitlementRepository: EntitlementRepository,
    consentRepository: ConsentRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activityRef: WeakReference<ComponentActivity>? = null

    @Volatile
    private var editorUnsaved = false

    private val allowed = combine(entitlementRepository.isPro, consentRepository.consent) { isPro, consent ->
        adsAllowed(isPro, consent)
    }.stateIn(scope, SharingStarted.Eagerly, false)

    private val coordinator = AdActionCoordinator(
        scope = scope,
        clock = System::currentTimeMillis,
        store = object : AdPacingStore {
            override suspend fun load(): AdPacingState = preferencesRepository.adPacing.first()

            override suspend fun save(state: AdPacingState) = preferencesRepository.setAdPacing(state)
        },
        shower = object : AdShower {
            override fun isForeground(): Boolean =
                activityRef?.get()?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

            override fun show(onResult: (Boolean) -> Unit): Boolean {
                val activity = activityRef?.get() ?: return false
                return adAdapter.showInterstitial(activity, onResult)
            }

            override fun requestLoad() = adAdapter.requestInterstitialLoad()
        },
        adsAllowed = { allowed.value }
    )

    fun start() {
        scope.launch { coordinator.start() }
    }

    /** The screen the ad would appear on. */
    fun attach(activity: ComponentActivity) {
        activityRef = WeakReference(activity)
    }

    fun report(moment: AdMoment, allowShow: Boolean = true) = coordinator.report(moment, allowShow)

    fun setEditorUnsaved(unsaved: Boolean) {
        editorUnsaved = unsaved
    }

    fun editorHasUnsavedChanges(): Boolean = editorUnsaved
}
