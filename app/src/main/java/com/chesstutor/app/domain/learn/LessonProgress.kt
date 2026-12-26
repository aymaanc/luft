package com.chesstutor.app.domain.learn

import kotlinx.coroutines.flow.Flow

/** Where the player is with one lesson (plan section 7.4, table `lesson_progress`). */
data class LessonProgress(
    val lessonId: String,
    /** The step to resume at; 0 once the lesson is finished. */
    val stepIndex: Int = 0,
    val stepCount: Int = 0,
    val completed: Boolean = false,
    /** Times finished. */
    val plays: Int = 0,
    val bestCleanChallenges: Int = 0,
    val challengeCount: Int = 0,
    /** Every challenge solved cleanly in one run, at least once. */
    val perfect: Boolean = false,
    val completedAt: Long? = null,
    /** When the lesson was last played, for Learn's Continue card (D112); null when not known. */
    val updatedAt: Long? = null,
) {
    val started: Boolean get() = completed || stepIndex > 0
}

/** What finishing a lesson changed, for the Done page. */
data class LessonCompletion(
    val firstTime: Boolean,
    val newlyPerfect: Boolean,
    val progress: LessonProgress,
)

/**
 * What finishing a lesson changes. A lesson stays completed, and perfect once every challenge
 * was solved cleanly in one run.
 */
object LessonCompletions {
    fun complete(lesson: Lesson, previous: LessonProgress?, result: LessonResult, now: Long): LessonCompletion {
        val firstTime = previous?.completed != true
        val newlyPerfect = result.perfect && lesson.quizCount > 0 && previous?.perfect != true
        val progress = LessonProgress(
            lessonId = lesson.id,
            stepIndex = 0,
            stepCount = lesson.steps.size,
            completed = true,
            plays = (previous?.plays ?: 0) + 1,
            bestCleanChallenges = maxOf(previous?.bestCleanChallenges ?: 0, result.cleanChallenges),
            challengeCount = lesson.quizCount,
            perfect = previous?.perfect == true || (result.perfect && lesson.quizCount > 0),
            completedAt = if (firstTime) now else previous?.completedAt,
        )
        return LessonCompletion(firstTime = firstTime, newlyPerfect = newlyPerfect, progress = progress)
    }
}

/** Lesson progress storage (Room in the app, in memory in tests). */
interface LessonProgressRepository {
    fun observe(): Flow<Map<String, LessonProgress>>

    suspend fun get(lessonId: String): LessonProgress?

    /** Remembers the step to resume at. A finished lesson stays finished. */
    suspend fun saveStep(lessonId: String, stepIndex: Int, stepCount: Int)

    /** Records a finished lesson. */
    suspend fun complete(lesson: Lesson, result: LessonResult): LessonCompletion
}
