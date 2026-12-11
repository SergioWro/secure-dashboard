package com.thread.core

/** Where a record came from (SRD 3.1). */
enum class EventSource { MANUAL, IMPORT, AI_SUGGESTION, AI_SUMMARY }

/** How sure the user is about the record (SRD 3.1). */
enum class Certainty { EXACT, APPROXIMATE, UNKNOWN }

/** Optional emotional marker (SRD 2.1). Stored by name. */
enum class Mood { HAPPY, CALM, EXCITED, GRATEFUL, SAD, TENSE, ANGRY, TIRED }

/** Timeline grouping granularity (SRD 4.1). */
enum class TimelineGrouping { DAY, MONTH, YEAR }
