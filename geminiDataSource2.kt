@file:Suppress("unused", "MemberVisibilityCanBePrivate")

package com.example.businesscardlive

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Rect
import androidx.annotation.RequiresPermission
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import io.objectbox.Box
import io.objectbox.BoxStore
import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id
import io.objectbox.kotlin.boxFor
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * ============================================================
 *  1. Application / ObjectBox
 * ============================================================
 */

class App : Application() {
    lateinit var boxStore: BoxStore
        private set

    override fun onCreate() {
        super.onCreate()
        boxStore = MyObjectBox.builder()
            .androidContext(this)
            .build()

        ServiceLocator.init(this, boxStore)
    }
}

/**
 * ============================================================
 *  2. Service Locator
 * ============================================================
 */

object ServiceLocator {
    private lateinit var appContext: Context
    private lateinit var boxStore: BoxStore

    lateinit var pendingIdentityStore: PendingIdentityStore
        private set

    lateinit var personRepository: PersonRepository
        private set

    lateinit var businessCardAnalyzer: BusinessCardAnalyzer
        private set

    lateinit var conversationFinalizer: ConversationFinalizer
        private set

    lateinit var liveFunctionHandler: LiveFunctionHandler
        private set

    lateinit var liveController: BusinessCardLiveController
        private set

    fun init(context: Context, store: BoxStore) {
        appContext = context.applicationContext
        boxStore = store

        val personBox = boxStore.boxFor<PersonEntity>()
        val businessCardBox = boxStore.boxFor<BusinessCardEntity>()
        val pendingBox = boxStore.boxFor<PendingIdentityEntity>()
        val summaryBox = boxStore.boxFor<ConversationSummaryEntity>()
        val faceTrackBox = boxStore.boxFor<FaceTrackStateEntity>()

        pendingIdentityStore = ObjectBoxPendingIdentityStore(pendingBox)

        personRepository = PersonRepository(
            personBox = personBox,
            businessCardBox = businessCardBox,
            summaryBox = summaryBox,
            pendingBox = pendingBox,
            faceTrackBox = faceTrackBox
        )

        businessCardAnalyzer = BusinessCardAnalyzer()

        conversationFinalizer = ConversationFinalizer(
            personRepository = personRepository
        )

        liveFunctionHandler = LiveFunctionHandler(
            pendingStore = pendingIdentityStore,
            businessCardAnalyzer = businessCardAnalyzer,
            personRepository = personRepository
        )

        liveController = BusinessCardLiveController(
            functionHandler = liveFunctionHandler
        )
    }

    fun getAppContext(): Context = appContext
}

/**
 * ============================================================
 *  3. Utility
 * ============================================================
 */

object JsonUtil {
    private val json = Json { ignoreUnknownKeys = true }

    fun <T> toJson(value: T): String = json.encodeToString(value)

    inline fun <reified T> fromJson(text: String): T = json.decodeFromString(text)
}

object FileUtil {

    fun saveJpegToAppFiles(
        context: Context,
        bytes: ByteArray,
        directoryName: String,
        fileName: String
    ): String {
        val dir = File(context.filesDir, directoryName)
        if (!dir.exists()) dir.mkdirs()

        val file = File(dir, fileName)
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun readBytes(path: String): ByteArray = File(path).readBytes()
}

/**
 * ============================================================
 *  4. Serializable Models
 * ============================================================
 */

@Serializable
data class BusinessCardFields(
    val nameKanji: String? = null,
    val nameReading: String? = null,
    val companyName: String? = null,
    val department: String? = null,
    val title: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val confidence: Float? = null,
    val rawText: String? = null
)

@Serializable
data class PersonConversationSummary(
    val summaryText: String,
    val topics: List<String> = emptyList(),
    val interests: List<String> = emptyList(),
    val followUps: List<String> = emptyList(),
    val promisedActions: List<String> = emptyList(),
    val notesForNextConversation: List<String> = emptyList(),
    val confidence: Float? = null
)

/**
 * ============================================================
 *  5. ObjectBox Entities
 * ============================================================
 */

@Entity
data class PersonEntity(
    @Id
    var id: Long = 0,

    var displayNameKanji: String? = null,
    var displayNameReading: String? = null,
    var companyName: String? = null,
    var department: String? = null,
    var title: String? = null,
    var email: String? = null,
    var phone: String? = null,

    var latestSummary: String? = null,
    var latestTopicsJson: String? = null,
    var latestInterestsJson: String? = null,
    var latestFollowUpsJson: String? = null,

    var createdAtMs: Long = 0,
    var updatedAtMs: Long = 0
)

@Entity
data class BusinessCardEntity(
    @Id
    var id: Long = 0,

    var turnId: String = "",
    var personId: Long = 0,

    var nameKanji: String? = null,
    var nameReading: String? = null,
    var companyName: String? = null,
    var department: String? = null,
    var title: String? = null,
    var email: String? = null,
    var phone: String? = null,

    var rawOcrText: String? = null,
    var extractionConfidence: Float = 0f,
    var cardImagePath: String? = null,
    var createdAtMs: Long = 0
)

@Entity
data class PendingIdentityEntity(
    @Id
    var id: Long = 0,

    var turnId: String = "",
    var faceTrackId: Int = -1,
    var candidatePersonId: Long = 0,

    var spokenName: String? = null,
    var spokenCompany: String? = null,
    var spokenDepartment: String? = null,
    var spokenTitle: String? = null,
    var transcript: String? = null,
    var faceImagePath: String? = null,

    var cardExchangeDetected: Boolean = false,
    var latestBusinessCardImagePath: String? = null,

    var createdAtMs: Long = 0,
    var updatedAtMs: Long = 0
)

@Entity
data class ConversationSummaryEntity(
    @Id
    var id: Long = 0,

    var personId: Long = 0,
    var turnId: String = "",

    var summaryText: String? = null,
    var topicsJson: String? = null,
    var interestsJson: String? = null,
    var followUpsJson: String? = null,
    var promisedActionsJson: String? = null,
    var notesForNextConversationJson: String? = null,

    var rawTranscript: String? = null,
    var createdAtMs: Long = 0
)

@Entity
data class FaceTrackStateEntity(
    @Id
    var id: Long = 0,

    var faceTrackId: Int = -1,
    var status: String = TrackStatus.UNKNOWN.name,
    var currentPersonCandidateId: Long = 0,
    var currentPersonScore: Float = 0f,
    var lastMatchedAtMs: Long = 0,
    var lastSeenAtMs: Long = 0,
    var bboxLeft: Int = 0,
    var bboxTop: Int = 0,
    var bboxRight: Int = 0,
    var bboxBottom: Int = 0,
    var bestFaceImagePath: String? = null,
    var introTurnId: String? = null,
    var pendingRegistrationId: String? = null
)

/**
 * ============================================================
 *  6. In-memory / Domain Models
 * ============================================================
 */

enum class TrackStatus {
    UNKNOWN,
    KNOWN_CANDIDATE,
    KNOWN_CONFIRMED,
    REGISTERING_NEW,
    TEMP_LOST
}

data class PersonMatchCandidate(
    val personId: Long,
    val similarity: Float,
    val matchedEmbeddingId: Long? = null
)

data class TurnConversationBuffer(
    val turnId: String,
    val faceTrackId: Int,
    val personCandidateId: Long?,
    val transcriptParts: MutableList<String> = mutableListOf()
) {
    fun append(text: String) {
        if (text.isNotBlank()) transcriptParts += text
    }

    fun fullTranscript(): String = transcriptParts.joinToString("\n")
}

data class IntroTurn(
    val turnId: String,
    val startedAtMs: Long,
    val activeFaceTrackId: Int,
    val initialTrackStatus: TrackStatus,
    val initialCandidatePersonId: Long?,
    var transcript: String? = null,
    var spokenName: String? = null,
    var spokenCompany: String? = null,
    var spokenDepartment: String? = null,
    var spokenTitle: String? = null,
    var cardExchangeDetected: Boolean = false,
    var confirmed: Boolean = false
)

/**
 * ============================================================
 *  7. PendingIdentityStore
 * ============================================================
 */

interface PendingIdentityStore {
    fun getCurrentTurnId(): String?
    fun getCurrentFaceTrackId(): Int?
    fun findByTurnId(turnId: String): PendingIdentityEntity?
    fun upsertPendingIdentity(identity: PendingIdentityEntity)
    fun attachBusinessCardImage(turnId: String, imagePath: String)
    fun setCurrentTurn(turnId: String, faceTrackId: Int)
    fun appendTranscript(turnId: String, text: String)
}

class ObjectBoxPendingIdentityStore(
    private val pendingBox: Box<PendingIdentityEntity>
) : PendingIdentityStore {

    @Volatile
    private var currentTurnId: String? = null

    @Volatile
    private var currentFaceTrackId: Int? = null

    override fun getCurrentTurnId(): String? = currentTurnId

    override fun getCurrentFaceTrackId(): Int? = currentFaceTrackId

    override fun setCurrentTurn(turnId: String, faceTrackId: Int) {
        currentTurnId = turnId
        currentFaceTrackId = faceTrackId
    }

    override fun findByTurnId(turnId: String): PendingIdentityEntity? {
        return pendingBox.all.firstOrNull { it.turnId == turnId }
    }

    override fun upsertPendingIdentity(identity: PendingIdentityEntity) {
        val now = System.currentTimeMillis()
        identity.updatedAtMs = now
        if (identity.createdAtMs == 0L) {
            identity.createdAtMs = now
        }
        pendingBox.put(identity)
        currentTurnId = identity.turnId
        currentFaceTrackId = identity.faceTrackId
    }

    override fun attachBusinessCardImage(turnId: String, imagePath: String) {
        val entity = findByTurnId(turnId) ?: return
        entity.latestBusinessCardImagePath = imagePath
        entity.cardExchangeDetected = true
        entity.updatedAtMs = System.currentTimeMillis()
        pendingBox.put(entity)
    }

    override fun appendTranscript(turnId: String, text: String) {
        val entity = findByTurnId(turnId) ?: return
        entity.transcript = listOfNotNull(entity.transcript, text)
            .joinToString(separator = "\n")
            .trim()
        entity.updatedAtMs = System.currentTimeMillis()
        pendingBox.put(entity)
    }
}

/**
 * ============================================================
 *  8. PersonMatcher
 * ============================================================
 */

interface PersonMatcher {
    fun findTopCandidates(faceImagePath: String, limit: Int = 3): List<PersonMatchCandidate>
}

class StubPersonMatcher : PersonMatcher {
    override fun findTopCandidates(faceImagePath: String, limit: Int): List<PersonMatchCandidate> {
        return emptyList()
    }
}

/**
 * ============================================================
 *  9. FaceTrackRegistry
 * ============================================================
 */

class FaceTrackRegistry(
    private val personMatcher: PersonMatcher,
    private val faceTrackBox: Box<FaceTrackStateEntity>
) {
    @Synchronized
    fun onFaceObserved(
        faceTrackId: Int,
        bbox: Rect,
        faceImagePath: String?,
        nowMs: Long
    ): FaceTrackStateEntity {
        val state = faceTrackBox.all.firstOrNull { it.faceTrackId == faceTrackId }
            ?: FaceTrackStateEntity(
                faceTrackId = faceTrackId,
                lastSeenAtMs = nowMs
            )

        state.lastSeenAtMs = nowMs
        state.bboxLeft = bbox.left
        state.bboxTop = bbox.top
        state.bboxRight = bbox.right
        state.bboxBottom = bbox.bottom
        if (faceImagePath != null) state.bestFaceImagePath = faceImagePath

        if (faceImagePath != null) {
            val top = personMatcher.findTopCandidates(faceImagePath, 1).firstOrNull()
            when {
                top == null -> {
                    state.status = TrackStatus.UNKNOWN.name
                    state.currentPersonCandidateId = 0
                    state.currentPersonScore = 0f
                }
                top.similarity >= 0.90f -> {
                    state.status = TrackStatus.KNOWN_CONFIRMED.name
                    state.currentPersonCandidateId = top.personId
                    state.currentPersonScore = top.similarity
                    state.lastMatchedAtMs = nowMs
                }
                top.similarity >= 0.75f -> {
                    state.status = TrackStatus.KNOWN_CANDIDATE.name
                    state.currentPersonCandidateId = top.personId
                    state.currentPersonScore = top.similarity
                    state.lastMatchedAtMs = nowMs
                }
                else -> {
                    state.status = TrackStatus.UNKNOWN.name
                    state.currentPersonCandidateId = 0
                    state.currentPersonScore = 0f
                }
            }
        }

        faceTrackBox.put(state)
        return state
    }

    fun get(faceTrackId: Int): FaceTrackStateEntity? {
        return faceTrackBox.all.firstOrNull { it.faceTrackId == faceTrackId }
    }

    fun getAll(): List<FaceTrackStateEntity> = faceTrackBox.all
}

/**
 * ============================================================
 *  10. IntroTurnCoordinator
 * ============================================================
 */

class IntroTurnCoordinator(
    private val pendingIdentityStore: PendingIdentityStore,
    private val faceTrackRegistry: FaceTrackRegistry
) {
    @Volatile
    private var currentTurn: IntroTurn? = null

    @Synchronized
    fun beginIntroTurn(
        activeFaceTrackId: Int,
        nowMs: Long = System.currentTimeMillis()
    ): IntroTurn {
        val state = faceTrackRegistry.get(activeFaceTrackId)

        val turn = IntroTurn(
            turnId = "intro_$nowMs",
            startedAtMs = nowMs,
            activeFaceTrackId = activeFaceTrackId,
            initialTrackStatus = state?.status?.let { TrackStatus.valueOf(it) } ?: TrackStatus.UNKNOWN,
            initialCandidatePersonId = state?.currentPersonCandidateId?.takeIf { it > 0L }
        )

        currentTurn = turn
        pendingIdentityStore.setCurrentTurn(turn.turnId, turn.activeFaceTrackId)

        pendingIdentityStore.upsertPendingIdentity(
            PendingIdentityEntity(
                turnId = turn.turnId,
                faceTrackId = turn.activeFaceTrackId,
                candidatePersonId = turn.initialCandidatePersonId ?: 0,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )

        return turn
    }

    @Synchronized
    fun appendTranscript(text: String) {
        val turn = currentTurn ?: return
        turn.transcript = listOfNotNull(turn.transcript, text)
            .joinToString(separator = "\n")
            .trim()
        pendingIdentityStore.appendTranscript(turn.turnId, text)
    }

    @Synchronized
    fun attachExtractedInfo(
        spokenName: String?,
        spokenCompany: String?,
        spokenDepartment: String?,
        spokenTitle: String?
    ) {
        val turn = currentTurn ?: return
        turn.spokenName = spokenName ?: turn.spokenName
        turn.spokenCompany = spokenCompany ?: turn.spokenCompany
        turn.spokenDepartment = spokenDepartment ?: turn.spokenDepartment
        turn.spokenTitle = spokenTitle ?: turn.spokenTitle

        val pending = pendingIdentityStore.findByTurnId(turn.turnId) ?: return
        pending.spokenName = turn.spokenName
        pending.spokenCompany = turn.spokenCompany
        pending.spokenDepartment = turn.spokenDepartment
        pending.spokenTitle = turn.spokenTitle
        pending.updatedAtMs = System.currentTimeMillis()
        pendingIdentityStore.upsertPendingIdentity(pending)
    }

    @Synchronized
    fun markBusinessCardExchangeDetected() {
        val turn = currentTurn ?: return
        turn.cardExchangeDetected = true
        val pending = pendingIdentityStore.findByTurnId(turn.turnId) ?: return
        pending.cardExchangeDetected = true
        pending.updatedAtMs = System.currentTimeMillis()
        pendingIdentityStore.upsertPendingIdentity(pending)
    }

    @Synchronized
    fun getCurrentTurn(): IntroTurn? = currentTurn

    @Synchronized
    fun finishTurn(confirm: Boolean) {
        currentTurn?.confirmed = confirm
        currentTurn = null
    }
}

/**
 * ============================================================
 *  11. Repository
 * ============================================================
 */

class PersonRepository(
    private val personBox: Box<PersonEntity>,
    private val businessCardBox: Box<BusinessCardEntity>,
    private val summaryBox: Box<ConversationSummaryEntity>,
    private val pendingBox: Box<PendingIdentityEntity>,
    private val faceTrackBox: Box<FaceTrackStateEntity>
) {

    fun findPersonById(personId: Long): PersonEntity? {
        if (personId <= 0L) return null
        return personBox.get(personId)
    }

    fun saveBusinessCardResult(
        pending: PendingIdentityEntity,
        fields: BusinessCardFields
    ): Long {
        val now = System.currentTimeMillis()
        val existing = pending.candidatePersonId.takeIf { it > 0L }?.let { personBox.get(it) }

        val person = if (existing == null) {
            PersonEntity(
                displayNameKanji = fields.nameKanji ?: pending.spokenName,
                displayNameReading = fields.nameReading,
                companyName = fields.companyName ?: pending.spokenCompany,
                department = fields.department ?: pending.spokenDepartment,
                title = fields.title ?: pending.spokenTitle,
                email = fields.email,
                phone = fields.phone,
                createdAtMs = now,
                updatedAtMs = now
            )
        } else {
            existing.apply {
                displayNameKanji = fields.nameKanji ?: displayNameKanji
                displayNameReading = fields.nameReading ?: displayNameReading
                companyName = fields.companyName ?: companyName
                department = fields.department ?: department
                title = fields.title ?: title
                email = fields.email ?: email
                phone = fields.phone ?: phone
                updatedAtMs = now
            }
        }

        val personId = personBox.put(person)

        businessCardBox.put(
            BusinessCardEntity(
                turnId = pending.turnId,
                personId = personId,
                nameKanji = fields.nameKanji,
                nameReading = fields.nameReading,
                companyName = fields.companyName,
                department = fields.department,
                title = fields.title,
                email = fields.email,
                phone = fields.phone,
                rawOcrText = fields.rawText,
                extractionConfidence = fields.confidence ?: 0f,
                cardImagePath = pending.latestBusinessCardImagePath,
                createdAtMs = now
            )
        )

        val faceTrackState = faceTrackBox.all.firstOrNull { it.faceTrackId == pending.faceTrackId }
        if (faceTrackState != null) {
            faceTrackState.status = TrackStatus.KNOWN_CONFIRMED.name
            faceTrackState.currentPersonCandidateId = personId
            faceTrackState.currentPersonScore = maxOf(faceTrackState.currentPersonScore, 0.95f)
            faceTrackState.lastMatchedAtMs = now
            faceTrackBox.put(faceTrackState)
        }

        return personId
    }

    fun saveConversationSummary(
        personId: Long,
        turnId: String,
        summary: PersonConversationSummary,
        rawTranscript: String?
    ) {
        val now = System.currentTimeMillis()

        summaryBox.put(
            ConversationSummaryEntity(
                personId = personId,
                turnId = turnId,
                summaryText = summary.summaryText,
                topicsJson = JsonUtil.toJson(summary.topics),
                interestsJson = JsonUtil.toJson(summary.interests),
                followUpsJson = JsonUtil.toJson(summary.followUps),
                promisedActionsJson = JsonUtil.toJson(summary.promisedActions),
                notesForNextConversationJson = JsonUtil.toJson(summary.notesForNextConversation),
                rawTranscript = rawTranscript,
                createdAtMs = now
            )
        )

        val person = personBox.get(personId) ?: return
        person.latestSummary = summary.summaryText
        person.latestTopicsJson = JsonUtil.toJson(summary.topics)
        person.latestInterestsJson = JsonUtil.toJson(summary.interests)
        person.latestFollowUpsJson = JsonUtil.toJson(summary.followUps)
        person.updatedAtMs = now
        personBox.put(person)
    }

    fun deletePendingByTurnId(turnId: String) {
        val target = pendingBox.all.firstOrNull { it.turnId == turnId } ?: return
        pendingBox.remove(target)
    }

    fun findLatestBusinessCardForPerson(personId: Long): BusinessCardEntity? {
        return businessCardBox.all
            .filter { it.personId == personId }
            .maxByOrNull { it.createdAtMs }
    }
}

/**
 * ============================================================
 *  12. Business Card Analyzer
 * ============================================================
 */

class BusinessCardAnalyzer {

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-2.5-flash"
        )
    }

    suspend fun extractFromFile(cardImagePath: String): BusinessCardFields {
        val bytes = FileUtil.readBytes(cardImagePath)

        val prompt = """
            Extract business card information from this image.
            Return STRICT JSON only with these keys:
            {
              "nameKanji": string|null,
              "nameReading": string|null,
              "companyName": string|null,
              "department": string|null,
              "title": string|null,
              "email": string|null,
              "phone": string|null,
              "confidence": number|null,
              "rawText": string|null
            }
            Rules:
            - Do not invent values.
            - If unclear, return null.
            - Preserve Japanese text exactly if visible.
            - If the reading/furigana is not visible, return null.
        """.trimIndent()

        val response = model.generateContent(
            content {
                text(prompt)
                inlineData(
                    mimeType = "image/jpeg",
                    data = bytes
                )
            }
        )

        val text = response.text?.trim().orEmpty()
        return JsonUtil.fromJson(text)
    }
}

/**
 * ============================================================
 *  13. Conversation Finalizer
 * ============================================================
 */

class ConversationFinalizer(
    private val personRepository: PersonRepository
) {
    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-2.5-flash"
        )
    }

    suspend fun finalizeConversation(
        personId: Long,
        turnId: String,
        transcript: String,
        knownPerson: PersonEntity?,
        card: BusinessCardFields?
    ) {
        val prompt = """
            You summarize networking/business conversations for contact management.
            Return STRICT JSON only with this schema:
            {
              "summaryText": string,
              "topics": string[],
              "interests": string[],
              "followUps": string[],
              "promisedActions": string[],
              "notesForNextConversation": string[],
              "confidence": number|null
            }

            Rules:
            - Do not invent facts.
            - Prefer business card data for official identity details.
            - Prefer transcript for interests, discussion topics, and follow-ups.
            - If unclear, omit rather than guess.

            Known person:
            - name: ${knownPerson?.displayNameKanji}
            - company: ${knownPerson?.companyName}
            - department: ${knownPerson?.department}
            - title: ${knownPerson?.title}

            Business card:
            - nameKanji: ${card?.nameKanji}
            - nameReading: ${card?.nameReading}
            - companyName: ${card?.companyName}
            - department: ${card?.department}
            - title: ${card?.title}
            - email: ${card?.email}
            - phone: ${card?.phone}

            Transcript:
            $transcript
        """.trimIndent()

        val response = model.generateContent(prompt)
        val summary = JsonUtil.fromJson<PersonConversationSummary>(response.text.orEmpty())

        personRepository.saveConversationSummary(
            personId = personId,
            turnId = turnId,
            summary = summary,
            rawTranscript = transcript
        )
    }
}

/**
 * ============================================================
 *  14. Firebase AI Logic tool definitions for 17.11.0
 * ============================================================
 */

object LiveToolsFactory {

    fun buildReadBusinessCardFunction(): FunctionDeclaration {
        return FunctionDeclaration(
            name = "readBusinessCard",
            description = "Read the latest captured business card for the current conversation turn and return structured contact fields.",
            parameters = mapOf(
                "turnId" to Schema.str("The current introduction turn ID.", false),
                "faceTrackId" to Schema.integer("The current face tracking ID.", false)
            ),
            optionalParameters = emptyList()
        )
    }

    fun buildExtractSelfIntroductionFunction(): FunctionDeclaration {
        return FunctionDeclaration(
            name = "extractSelfIntroduction",
            description = "Save the person's spoken self-introduction details for the current turn.",
            parameters = mapOf(
                "turnId" to Schema.str("The current introduction turn ID.", false),
                "spokenName" to Schema.str("The spoken full name, if available.", true),
                "company" to Schema.str("The spoken company name, if available.", true),
                "department" to Schema.str("The spoken department, if available.", true),
                "title" to Schema.str("The spoken title, if available.", true)
            ),
            optionalParameters = listOf("spokenName", "company", "department", "title")
        )
    }

    fun buildMarkBusinessCardExchangeFunction(): FunctionDeclaration {
        return FunctionDeclaration(
            name = "markBusinessCardExchange",
            description = "Mark that a business card has been exchanged or shown for the current turn.",
            parameters = mapOf(
                "turnId" to Schema.str("The current introduction turn ID.", false)
            ),
            optionalParameters = emptyList()
        )
    }

    fun buildTool(): Tool {
        return Tool.functionDeclarations(
            listOf(
                buildReadBusinessCardFunction(),
                buildExtractSelfIntroductionFunction(),
                buildMarkBusinessCardExchangeFunction()
            )
        )
    }
}

/**
 * ============================================================
 *  15. Live Function Handler
 * ============================================================
 */

class LiveFunctionHandler(
    private val pendingStore: PendingIdentityStore,
    private val businessCardAnalyzer: BusinessCardAnalyzer,
    private val personRepository: PersonRepository
) {
    fun handle(functionCall: FunctionCallPart): FunctionResponsePart {
        return when (functionCall.name) {
            "readBusinessCard" -> runBlocking {
                handleReadBusinessCard(functionCall)
            }

            "extractSelfIntroduction" -> runBlocking {
                handleExtractSelfIntroduction(functionCall)
            }

            "markBusinessCardExchange" -> runBlocking {
                handleMarkBusinessCardExchange(functionCall)
            }

            else -> {
                FunctionResponsePart(
                    name = functionCall.name,
                    response = buildJsonObject {
                        put("success", false)
                        put("reason", "Unknown function")
                    },
                    id = functionCall.id
                )
            }
        }
    }

    private suspend fun handleReadBusinessCard(
        functionCall: FunctionCallPart
    ): FunctionResponsePart {
        val turnId = functionCall.args["turnId"]
            ?.toString()
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
            ?: pendingStore.getCurrentTurnId()
            ?: return error(functionCall, "turnId not found")

        val pending = pendingStore.findByTurnId(turnId)
            ?: return error(functionCall, "pending identity not found")

        val imagePath = pending.latestBusinessCardImagePath
            ?: return error(functionCall, "business card image path not found")

        return try {
            val fields = businessCardAnalyzer.extractFromFile(imagePath)
            val personId = personRepository.saveBusinessCardResult(pending, fields)

            FunctionResponsePart(
                name = functionCall.name,
                response = buildJsonObject {
                    put("success", true)
                    put("turnId", pending.turnId)
                    put("faceTrackId", pending.faceTrackId)
                    put("personId", personId)
                    put("nameKanji", fields.nameKanji)
                    put("nameReading", fields.nameReading)
                    put("companyName", fields.companyName)
                    put("department", fields.department)
                    put("title", fields.title)
                    put("email", fields.email)
                    put("phone", fields.phone)
                    put("confidence", fields.confidence)
                },
                id = functionCall.id
            )
        } catch (e: Throwable) {
            error(functionCall, "OCR failed: ${e.message}")
        }
    }

    private suspend fun handleExtractSelfIntroduction(
        functionCall: FunctionCallPart
    ): FunctionResponsePart {
        val turnId = functionCall.args["turnId"]
            ?.toString()
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
            ?: pendingStore.getCurrentTurnId()
            ?: return error(functionCall, "turnId not found")

        val spokenName = functionCall.args["spokenName"]?.toString()?.trim('"')
        val company = functionCall.args["company"]?.toString()?.trim('"')
        val department = functionCall.args["department"]?.toString()?.trim('"')
        val title = functionCall.args["title"]?.toString()?.trim('"')

        val pending = pendingStore.findByTurnId(turnId)
            ?: return error(functionCall, "pending identity not found")

        pending.spokenName = spokenName ?: pending.spokenName
        pending.spokenCompany = company ?: pending.spokenCompany
        pending.spokenDepartment = department ?: pending.spokenDepartment
        pending.spokenTitle = title ?: pending.spokenTitle
        pending.updatedAtMs = System.currentTimeMillis()
        pendingStore.upsertPendingIdentity(pending)

        return FunctionResponsePart(
            name = functionCall.name,
            response = buildJsonObject {
                put("success", true)
                put("turnId", turnId)
                put("faceTrackId", pending.faceTrackId)
            },
            id = functionCall.id
        )
    }

    private suspend fun handleMarkBusinessCardExchange(
        functionCall: FunctionCallPart
    ): FunctionResponsePart {
        val turnId = functionCall.args["turnId"]
            ?.toString()
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
            ?: pendingStore.getCurrentTurnId()
            ?: return error(functionCall, "turnId not found")

        val pending = pendingStore.findByTurnId(turnId)
            ?: return error(functionCall, "pending identity not found")

        pending.cardExchangeDetected = true
        pending.updatedAtMs = System.currentTimeMillis()
        pendingStore.upsertPendingIdentity(pending)

        return FunctionResponsePart(
            name = functionCall.name,
            response = buildJsonObject {
                put("success", true)
                put("turnId", turnId)
                put("faceTrackId", pending.faceTrackId)
            },
            id = functionCall.id
        )
    }

    private fun error(
        functionCall: FunctionCallPart,
        reason: String
    ): FunctionResponsePart {
        return FunctionResponsePart(
            name = functionCall.name,
            response = buildJsonObject {
                put("success", false)
                put("reason", reason)
            },
            id = functionCall.id
        )
    }
}

/**
 * ============================================================
 *  16. Live Controller
 * ============================================================
 */

class BusinessCardLiveController(
    private val functionHandler: LiveFunctionHandler
) {
    private val liveModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = "gemini-2.5-flash-native-audio-preview-12-2025",
            generationConfig = liveGenerationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
            },
            tools = listOf(LiveToolsFactory.buildTool()),
            systemInstruction = content {
                text(
                    """
                    You assist with self-introduction and business card exchange.
                    When the person introduces themselves, call extractSelfIntroduction.
                    When a business card is exchanged or shown, call markBusinessCardExchange and then readBusinessCard.
                    Do not guess official contact details from speech alone.
                    Use readBusinessCard results as the source of truth for:
                    - nameKanji
                    - nameReading
                    - companyName
                    - department
                    - title
                    - email
                    - phone
                    If any field is missing or uncertain, ask a short confirmation question.
                    """.trimIndent()
                )
            }
        )
    }

    private var session: LiveSession? = null

    suspend fun connect() {
        session = liveModel.connect()
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startConversation(
        onInputTranscript: ((String) -> Unit)? = null,
        onOutputTranscript: ((String) -> Unit)? = null
    ) {
        val s = requireNotNull(session)

        s.startAudioConversation(
            functionCallHandler = { functionCall ->
                functionHandler.handle(functionCall)
            },
            transcriptHandler = { inputTranscript, outputTranscript ->
                val inputText = inputTranscript.text
                val outputText = outputTranscript.text

                if (!inputText.isNullOrBlank()) {
                    onInputTranscript?.invoke(inputText)
                }
                if (!outputText.isNullOrBlank()) {
                    onOutputTranscript?.invoke(outputText)
                }
            },
            enableInterruptions = true
        )
    }

    fun sendText(text: String) {
        session?.send(text)
    }

    fun notifyCurrentTurn(turnId: String, faceTrackId: Int, candidatePersonId: Long?) {
        session?.send(
            """
            Current turn context:
            - turnId: $turnId
            - faceTrackId: $faceTrackId
            - candidatePersonId: ${candidatePersonId ?: "null"}

            If the person is introducing themselves, use extractSelfIntroduction.
            If a business card is exchanged or shown, use markBusinessCardExchange and then readBusinessCard.
            """.trimIndent()
        )
    }

    fun stopConversation() {
        session?.stopAudioConversation()
    }

    fun close() {
        session?.close()
        session = null
    }
}

/**
 * ============================================================
 *  17. Session Orchestrator
 * ============================================================
 */

class BusinessIntroductionOrchestrator(
    private val context: Context,
    private val pendingStore: PendingIdentityStore,
    private val repository: PersonRepository,
    private val introTurnCoordinator: IntroTurnCoordinator,
    private val liveController: BusinessCardLiveController,
    private val conversationFinalizer: ConversationFinalizer
) {
    private val transcriptBuffers = linkedMapOf<String, TurnConversationBuffer>()

    suspend fun connectLive() {
        liveController.connect()
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startLiveConversation() {
        liveController.startConversation(
            onInputTranscript = { text ->
                val turnId = pendingStore.getCurrentTurnId()
                if (turnId != null) {
                    pendingStore.appendTranscript(turnId, text)
                    transcriptBuffers[turnId]?.append(text)
                    introTurnCoordinator.appendTranscript(text)
                }
            },
            onOutputTranscript = { _ ->
            }
        )
    }

    fun beginIntroductionForFaceTrack(activeFaceTrackId: Int) {
        val turn = introTurnCoordinator.beginIntroTurn(activeFaceTrackId)
        transcriptBuffers[turn.turnId] = TurnConversationBuffer(
            turnId = turn.turnId,
            faceTrackId = turn.activeFaceTrackId,
            personCandidateId = turn.initialCandidatePersonId
        )

        liveController.notifyCurrentTurn(
            turnId = turn.turnId,
            faceTrackId = turn.activeFaceTrackId,
            candidatePersonId = turn.initialCandidatePersonId
        )

        when (turn.initialTrackStatus) {
            TrackStatus.KNOWN_CONFIRMED -> {
                liveController.sendText(
                    "以前お会いした方の可能性があります。違っていればお名前とご所属をお願いします。"
                )
            }
            TrackStatus.KNOWN_CANDIDATE -> {
                liveController.sendText(
                    "お名前とご所属を確認させてください。"
                )
            }
            else -> {
                liveController.sendText(
                    "はじめまして。お名前とご所属をお願いします。"
                )
            }
        }
    }

    fun onBusinessCardCaptured(turnId: String, jpegBytes: ByteArray) {
        val path = FileUtil.saveJpegToAppFiles(
            context = context,
            bytes = jpegBytes,
            directoryName = "business_cards",
            fileName = "$turnId.jpg"
        )

        pendingStore.attachBusinessCardImage(turnId, path)

        val pending = pendingStore.findByTurnId(turnId)
        if (pending != null) {
            liveController.notifyCurrentTurn(
                turnId = pending.turnId,
                faceTrackId = pending.faceTrackId,
                candidatePersonId = pending.candidatePersonId.takeIf { it > 0L }
            )
            liveController.sendText(
                "名刺画像が利用可能です。必要であれば readBusinessCard を呼んでください。"
            )
        }
    }

    suspend fun finishConversationAndSummarize() {
        val turnId = pendingStore.getCurrentTurnId() ?: return
        val pending = pendingStore.findByTurnId(turnId) ?: return

        val personId = when {
            pending.candidatePersonId > 0L -> pending.candidatePersonId
            else -> {
                repository.saveBusinessCardResult(
                    pending = pending,
                    fields = BusinessCardFields(
                        nameKanji = pending.spokenName,
                        companyName = pending.spokenCompany,
                        department = pending.spokenDepartment,
                        title = pending.spokenTitle
                    )
                )
            }
        }

        val knownPerson = repository.findPersonById(personId)
        val latestCard = repository.findLatestBusinessCardForPerson(personId)
        val cardFields = latestCard?.let {
            BusinessCardFields(
                nameKanji = it.nameKanji,
                nameReading = it.nameReading,
                companyName = it.companyName,
                department = it.department,
                title = it.title,
                email = it.email,
                phone = it.phone,
                confidence = it.extractionConfidence,
                rawText = it.rawOcrText
            )
        }

        val transcript = transcriptBuffers[turnId]?.fullTranscript()
            ?: pending.transcript.orEmpty()

        conversationFinalizer.finalizeConversation(
            personId = personId,
            turnId = turnId,
            transcript = transcript,
            knownPerson = knownPerson,
            card = cardFields
        )

        repository.deletePendingByTurnId(turnId)
        transcriptBuffers.remove(turnId)
        introTurnCoordinator.finishTurn(confirm = true)
    }

    fun stopLiveConversation() {
        liveController.stopConversation()
    }

    fun closeLive() {
        liveController.close()
    }
}

/**
 * ============================================================
 *  18. Example bootstrap helper
 * ============================================================
 */

object ExampleBootstrap {

    fun createOrchestrator(context: Context): BusinessIntroductionOrchestrator {
        val boxStore = (context.applicationContext as App).boxStore

        val faceTrackRegistry = FaceTrackRegistry(
            personMatcher = StubPersonMatcher(),
            faceTrackBox = boxStore.boxFor()
        )

        val introTurnCoordinator = IntroTurnCoordinator(
            pendingIdentityStore = ServiceLocator.pendingIdentityStore,
            faceTrackRegistry = faceTrackRegistry
        )

        return BusinessIntroductionOrchestrator(
            context = context,
            pendingStore = ServiceLocator.pendingIdentityStore,
            repository = ServiceLocator.personRepository,
            introTurnCoordinator = introTurnCoordinator,
            liveController = ServiceLocator.liveController,
            conversationFinalizer = ServiceLocator.conversationFinalizer
        )
    }
}