/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.auth.SessionManager
import com.gallbladderz.openkick.core.network.KickSessionGeneration
import com.gallbladderz.openkick.core.network.api.RewardsApi
import com.gallbladderz.openkick.core.network.dto.RewardAccountLevel
import com.gallbladderz.openkick.core.network.dto.RewardStreak
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

internal enum class RewardsError { LOAD, CLAIM, SESSION, RATE_LIMIT, UNAVAILABLE }

internal data class RewardsUiState(
    val generation: Long? = null,
    val challenges: List<RewardChallenge>? = null,
    val level: RewardAccountLevel? = null,
    val streak: RewardStreak? = null,
    val accountProgressChecked: Boolean = false,
    val refreshing: Boolean = false,
    val opening: RewardWindow? = null,
    val opened: RewardWindow? = null,
    val error: RewardsError? = null
) {
    val busy: Boolean get() = refreshing || opening != null
}

internal class RewardsViewModel(
    private val api: RewardsApi,
    private val session: SessionManager
) : ViewModel() {
    private val _state = MutableStateFlow(RewardsUiState(generation = session.sessionGeneration.value))
    val state = _state.asStateFlow()
    private var request: Job? = null

    init {
        viewModelScope.launch {
            session.sessionGeneration.collect { generation ->
                if (_state.value.generation != generation) {
                    request?.cancel()
                    _state.value = RewardsUiState(generation = generation)
                }
            }
        }
    }

    fun refresh(generation: Long, automatic: Boolean = false) {
        if (!isCurrent(generation)) return
        val current = _state.value
        if (current.busy) return
        if (automatic && current.error in setOf(RewardsError.SESSION, RewardsError.RATE_LIMIT, RewardsError.UNAVAILABLE)) return

        _state.value = current.copy(refreshing = true, error = null)
        request = viewModelScope.launch {
            try {
                coroutineScope {
                    launch { refreshAccountProgress(generation) }
                    try {
                        updateChallenges(generation, load(generation))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        update(generation) { it.copy(error = e.toRewardsError(RewardsError.LOAD)) }
                    }
                }
            } finally {
                update(generation) { it.copy(refreshing = false) }
            }
        }
    }

    fun claim(generation: Long, window: RewardWindow) {
        if (!isCurrent(generation)) return
        val current = _state.value
        if (current.busy || current.challenges.orEmpty().none { it.window == window && it.canClaim(Instant.now()) }) return

        _state.value = current.copy(opening = window, error = null)
        request = viewModelScope.launch {
            try {
                val latest = load(generation)
                updateChallenges(generation, latest)
                val challenge = latest.firstOrNull { it.window == window } ?: return@launch
                if (!isCurrent(generation) || !challenge.canClaim(Instant.now())) return@launch

                try {
                    val response = api.claim(window.id, KickSessionGeneration(generation))
                    if (!response.isSuccessful) {
                        response.errorBody()?.close()
                        throw HttpException(response)
                    }
                    response.body()?.close()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val error = e.toRewardsError(RewardsError.CLAIM)
                    val refreshed = if (error == RewardsError.CLAIM) reloadAfterClaim(generation) else null
                    if (refreshed.orEmpty().none { it.window == window && it.status == RewardStatus.CLAIMED }) throw e
                    update(generation) { it.copy(opened = window) }
                    refreshAccountProgress(generation)
                    return@launch
                }

                update(generation) { state ->
                    state.copy(
                        challenges = state.challenges?.map {
                            if (it.window == window) it.copy(status = RewardStatus.CLAIMED) else it
                        }
                    )
                }
                reloadAfterClaim(generation)
                update(generation) { it.copy(opened = window) }
                refreshAccountProgress(generation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                update(generation) { it.copy(error = e.toRewardsError(RewardsError.CLAIM)) }
            } finally {
                update(generation) { it.copy(opening = null) }
            }
        }
    }

    fun dismissOpened(generation: Long) = update(generation) { it.copy(opened = null) }

    private suspend fun load(generation: Long) =
        parseRewardChallenges(api.challenges(KickSessionGeneration(generation)))

    private suspend fun refreshAccountProgress(generation: Long) {
        if (!isCurrent(generation)) return
        val sessionTag = KickSessionGeneration(generation)
        coroutineScope {
            launch {
                refreshAccountMetric(generation, { api.level(sessionTag).data }) { state, level -> state.copy(level = level) }
            }
            launch {
                refreshAccountMetric(generation, { api.streak(sessionTag).data }) { state, streak -> state.copy(streak = streak) }
            }
        }
        update(generation) { it.copy(accountProgressChecked = true) }
    }

    private suspend fun <T> refreshAccountMetric(
        generation: Long,
        fetch: suspend () -> T,
        apply: (RewardsUiState, T) -> RewardsUiState
    ) {
        try {
            val metric = fetch()
            update(generation) { apply(it, metric) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun reloadAfterClaim(generation: Long): List<RewardChallenge>? {
        if (!isCurrent(generation)) return null
        return try {
            load(generation).also { updateChallenges(generation, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            update(generation) { it.copy(error = e.toRewardsError(RewardsError.LOAD)) }
            null
        }
    }

    private fun updateChallenges(generation: Long, challenges: List<RewardChallenge>) = update(generation) { state ->
        val claimed = state.challenges.orEmpty().filter { it.status == RewardStatus.CLAIMED }.associateBy { it.window }
        state.copy(challenges = challenges.map { challenge ->
            val previous = claimed[challenge.window]
            if (previous == null || challenge.window.endsAt == null) challenge else challenge.copy(
                status = RewardStatus.CLAIMED,
                winner = challenge.winner ?: previous.winner
            )
        })
    }

    private fun update(generation: Long, transform: (RewardsUiState) -> RewardsUiState) {
        if (isCurrent(generation)) _state.value = transform(_state.value)
    }

    private fun isCurrent(generation: Long): Boolean = session.mode.value == AppMode.AUTHENTICATED &&
        session.sessionGeneration.value == generation && _state.value.generation == generation
}

private fun Exception.toRewardsError(fallback: RewardsError): RewardsError = when ((this as? HttpException)?.code()) {
    401 -> RewardsError.SESSION
    403 -> RewardsError.UNAVAILABLE
    429 -> RewardsError.RATE_LIMIT
    else -> fallback
}
