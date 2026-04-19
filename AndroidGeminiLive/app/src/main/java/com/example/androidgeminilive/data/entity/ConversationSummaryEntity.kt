package com.example.androidgeminilive.data.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

@Entity
data class ConversationSummaryEntity(
    @Id var id: Long = 0,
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
