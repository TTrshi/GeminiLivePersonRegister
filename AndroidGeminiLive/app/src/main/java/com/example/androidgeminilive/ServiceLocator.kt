package com.example.androidgeminilive

import android.content.Context
import com.example.androidgeminilive.analysis.ConversationFinalizer
import com.example.androidgeminilive.coordinator.BusinessIntroductionOrchestrator
import com.example.androidgeminilive.coordinator.IntroTurnCoordinator
import com.example.androidgeminilive.data.entity.BusinessCardEntity
import com.example.androidgeminilive.data.entity.ConversationSummaryEntity
import com.example.androidgeminilive.data.entity.FaceEmbeddingEntity
import com.example.androidgeminilive.data.entity.FaceTrackStateEntity
import com.example.androidgeminilive.data.entity.PendingIdentityEntity
import com.example.androidgeminilive.data.entity.PersonEntity
import com.example.androidgeminilive.data.repository.PersonRepository
import com.example.androidgeminilive.data.store.ObjectBoxPendingIdentityStore
import com.example.androidgeminilive.data.store.PendingIdentityStore
import com.example.androidgeminilive.face.FaceEmbeddingExtractor
import com.example.androidgeminilive.face.FaceTrackRegistry
import com.example.androidgeminilive.face.IdentityHysteresis
import com.example.androidgeminilive.face.ObjectBoxPersonMatcher
import com.example.androidgeminilive.face.PersonMatcher
import com.example.androidgeminilive.face.RecognitionGate
import com.example.androidgeminilive.face.RealtimeRecognitionPipeline
import com.example.androidgeminilive.face.TemporalIdentityResolver
import com.example.androidgeminilive.live.BusinessCardLiveController
import com.example.androidgeminilive.live.LiveFunctionHandler
import io.objectbox.BoxStore
import io.objectbox.kotlin.boxFor

object ServiceLocator {
    private lateinit var appContext: Context
    private lateinit var boxStore: BoxStore

    lateinit var pendingIdentityStore: PendingIdentityStore
        private set
    lateinit var personRepository: PersonRepository
        private set
    lateinit var conversationFinalizer: ConversationFinalizer
        private set
    lateinit var liveFunctionHandler: LiveFunctionHandler
        private set
    lateinit var liveController: BusinessCardLiveController
        private set
    lateinit var faceEmbeddingExtractor: FaceEmbeddingExtractor
        private set
    lateinit var personMatcher: PersonMatcher
        private set
    lateinit var recognitionGate: RecognitionGate
        private set
    lateinit var temporalIdentityResolver: TemporalIdentityResolver
        private set
    lateinit var identityHysteresis: IdentityHysteresis
        private set

    fun init(context: Context, store: BoxStore) {
        appContext = context.applicationContext
        boxStore = store

        val personBox = boxStore.boxFor<PersonEntity>()
        val businessCardBox = boxStore.boxFor<BusinessCardEntity>()
        val pendingBox = boxStore.boxFor<PendingIdentityEntity>()
        val summaryBox = boxStore.boxFor<ConversationSummaryEntity>()
        val faceTrackBox = boxStore.boxFor<FaceTrackStateEntity>()
        val embeddingBox = boxStore.boxFor<FaceEmbeddingEntity>()

        pendingIdentityStore = ObjectBoxPendingIdentityStore(pendingBox)
        faceEmbeddingExtractor = FaceEmbeddingExtractor(appContext)
        personMatcher = ObjectBoxPersonMatcher(embeddingBox, faceEmbeddingExtractor)
        recognitionGate = RecognitionGate()
        temporalIdentityResolver = TemporalIdentityResolver()
        identityHysteresis = IdentityHysteresis()

        personRepository = PersonRepository(
            personBox, businessCardBox, summaryBox, pendingBox,
            faceTrackBox, embeddingBox, faceEmbeddingExtractor
        )

        conversationFinalizer = ConversationFinalizer(personRepository)

        // OCR は Gemini Live セッション側で行うため BusinessCardAnalyzer は不要
        liveFunctionHandler = LiveFunctionHandler(pendingIdentityStore, personRepository)
        liveController = BusinessCardLiveController(liveFunctionHandler)
    }

    fun createRealtimeRecognitionPipeline(): RealtimeRecognitionPipeline {
        return RealtimeRecognitionPipeline(
            appContext = appContext,
            matcher = personMatcher,
            gate = recognitionGate,
            resolver = temporalIdentityResolver,
            hysteresis = identityHysteresis
        )
    }

    fun createOrchestrator(): BusinessIntroductionOrchestrator {
        val faceTrackRegistry = FaceTrackRegistry(
            personMatcher = personMatcher,
            faceTrackBox = boxStore.boxFor()
        )
        val introTurnCoordinator = IntroTurnCoordinator(pendingIdentityStore, faceTrackRegistry)
        return BusinessIntroductionOrchestrator(
            context = appContext,
            pendingStore = pendingIdentityStore,
            repository = personRepository,
            introTurnCoordinator = introTurnCoordinator,
            liveController = liveController,
            conversationFinalizer = conversationFinalizer
        )
    }

    fun getAppContext(): Context = appContext
}
