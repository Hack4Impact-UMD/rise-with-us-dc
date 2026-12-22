package org.hack4impact.risedc.transit.trip

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.Arrival
import org.hack4impact.risedc.core.data.transit.ArrivalStatus
import org.hack4impact.risedc.core.data.transit.ArrivalsResult
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.core.data.transit.TripCheckpoint
import org.hack4impact.risedc.core.data.transit.TripCheckpointStore
import org.hack4impact.risedc.core.data.transit.progress.Fix
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TripEvent
import org.hack4impact.risedc.core.data.transit.progress.TripProgress
import org.hack4impact.risedc.core.data.transit.progress.TripProgressState
import kotlin.time.Clock

private const val TICK_MILLIS = 1_000L
private const val ARRIVALS_EVERY_MILLIS = 30_000L

/** The trip being followed, if any. */
data class ActiveTrip(
    val trip: Trip,
    val progress: TripProgressState,
    /** The trip lacks a position the engine needs, so it isn't followed. */
    val cantFollow: Boolean = false,
    /** Why location stopped (denied, approximate only, turned off), so the trip isn't followed. */
    val locationProblem: LocationResult? = null,
    /** Set when the dev page's practice track drives the trip instead of the device's position. */
    val practice: PracticeControls? = null,
    /** The soonest arrival for the wait step the person is on, if WMATA gave one. */
    val nextArrival: Arrival? = null,
    /** "Leave this trip?" is open. Kept here, not on a screen, so it lasts while the step changes underneath. */
    val confirmingLeave: Boolean = false,
)

data class PracticeControls(val speed: Int, val paused: Boolean = false)

/** A location update, or the end of updates because of a lasting problem (already recorded). */
private sealed interface Located {
    data class Result(val result: LocationResult) : Located

    data object Ended : Located
}

/**
 * Follows one trip across the step screens: feeds the engine positions, arrivals and a clock tick each second,
 * and saves a checkpoint on each step change. Location and arrivals are only asked for while the app is in the
 * foreground ([setInForeground]); background tracking would need a different permission (task 20).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions") // one small function per thing the trip screens can do
class TripSession(
    private val locationProvider: LocationProvider,
    private val checkpoints: TripCheckpointStore,
    /** Arrivals for a wait step, given the step after it too; null for any other step. */
    private val arrivalsFor: suspend (TripStep, TripStep?) -> ArrivalsResult?,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    /**
     * Deletes a planned trip once it ends (arrived or left): its first walk names a street near where the person
     * started, so it isn't kept after it's needed.
     */
    private val forget: suspend (Trip) -> Unit = {},
) {
    private var job: Job? = null
    private val inForeground = MutableStateFlow(true)
    private val mutableActive = MutableStateFlow<ActiveTrip?>(null)
    val active: StateFlow<ActiveTrip?> = mutableActive.asStateFlow()

    /** Follows [trip] by the device's position, from [checkpoint] if it is for this trip and still fits it. */
    fun start(trip: Trip, checkpoint: TripCheckpoint?) {
        cancel()
        val progress = checkpoint?.takeIf { it.tripId == trip.id }
            ?.let { TripProgress.resume(trip, it.stepIndex, it.phase, it.lastStopPassed) }
            ?: TripProgress.start(trip)
        if (TripProgress.missingPositions(trip).isNotEmpty()) {
            mutableActive.value = ActiveTrip(trip, progress, cantFollow = true)
            return
        }
        mutableActive.value = ActiveTrip(trip, progress)
        save()
        job = scope.launch {
            // Only while the app is visible: no reason to wake every second in the background.
            val ticks = launch {
                inForeground.collectLatest { visible ->
                    while (visible) {
                        delay(TICK_MILLIS)
                        handle(TripEvent.Tick(now()))
                    }
                }
            }
            val arrivals = launch { followArrivals() }
            // Cancelling the inner flow when the app leaves the foreground stops the device's updates.
            inForeground.flatMapLatest { visible ->
                if (visible) {
                    locationProvider.locationUpdates().map<LocationResult, Located>(Located::Result)
                        // Ended normally (not cancelled): the provider hit a lasting problem.
                        .onCompletion { cause -> if (cause == null) emit(Located.Ended) }
                } else {
                    emptyFlow()
                }
            }.onEach { located ->
                // Updates ended without saying why: still stop following, and say so rather than go quiet.
                if (located is Located.Ended && mutableActive.value?.locationProblem == null) {
                    val unknown = LocationResult.Unavailable(LocationResult.Unavailable.Reason.TimedOut)
                    mutableActive.update { it?.copy(locationProblem = unknown) }
                }
            }.takeWhile { it is Located.Result }.collect { located ->
                val result = (located as Located.Result).result
                when (result) {
                    // The engine times fixes by when they arrive, so a stale cached one can't count as fresh.
                    is LocationResult.Success ->
                        handle(TripEvent.Position(Fix(result.lat, result.lng, result.accuracyMeters, now())))
                    // A missed fix is passing; the ticks show it as "finding where you are".
                    is LocationResult.Unavailable if result.reason == LocationResult.Unavailable.Reason.NoFix -> Unit
                    else -> mutableActive.update { it?.copy(locationProblem = result) }
                }
            }
            ticks.cancel()
            arrivals.cancel()
        }
    }

    /** Starts again from where the trip had got to, for example after location permission was granted. */
    fun retry() {
        val active = mutableActive.value ?: return
        start(active.trip, active.checkpoint())
    }

    /**
     * Goes back to the start of the part of the trip the person is on (the walk, or the wait and ride), for when
     * the app moved on too early. The engine catches up from there with the next fixes.
     */
    fun startPartAgain() {
        val active = mutableActive.value ?: return
        val start = active.trip.partStart(active.progress.stepIndex)
        mutableActive.value = active.copy(progress = TripProgress.startAt(active.trip, start))
        save()
    }

    /** Plays the practice track instead of following the device's position. Nothing is saved. */
    fun startPractice(trip: Trip, speed: Int) {
        cancel()
        mutableActive.value = ActiveTrip(trip, TripProgress.start(trip), practice = PracticeControls(speed))
        val track = PracticePlayback(practiceTrack(trip)) { event ->
            handle(event)
            // Pretend arrivals, since a practice run doesn't call WMATA.
            mutableActive.update { it?.copy(nextArrival = it.practiceArrival()) }
        }
        job = scope.launch {
            while (!track.finished && mutableActive.value?.progress?.phase != Phase.ARRIVED) {
                delay(TICK_MILLIS / (mutableActive.value?.practice?.speed ?: 1))
                track.paused = mutableActive.value?.practice?.paused == true
                track.advance(TICK_MILLIS)
            }
        }
    }

    /** Called from the app's lifecycle: location and arrivals pause while the app isn't visible. */
    fun setInForeground(visible: Boolean) {
        inForeground.value = visible
    }

    fun setPractice(controls: PracticeControls) = mutableActive.update { it?.copy(practice = controls) }

    /** Leaves the trip and forgets it. Leaving a practice run keeps a real trip's checkpoint. */
    fun stop() {
        cancel()
        val active = mutableActive.value
        if (active?.practice == null) checkpoints.clear()
        if (active != null && active.practice == null && active.trip.source == TripSource.AD_HOC) {
            scope.launch { forget(active.trip) }
        }
        mutableActive.value = null
    }

    /** Opens or closes "Leave this trip?". */
    fun askToLeave(asking: Boolean) = mutableActive.update { it?.copy(confirmingLeave = asking) }

    private fun cancel() {
        job?.cancel()
        job = null
    }

    /** While on a wait step, asks for arrivals every 30 s; an arriving bus or train turns Wait into Get on. */
    private suspend fun followArrivals() {
        combine(mutableActive.map { it?.waitingAt() }, inForeground) { index, visible -> index?.takeIf { visible } }
            .distinctUntilChanged().collectLatest { index ->
                mutableActive.update { it?.withArrival(null) }
                val steps = mutableActive.value?.trip?.steps.orEmpty()
                val step = index?.let(steps::getOrNull) ?: return@collectLatest
                while (true) {
                    val result = arrivalsOrNull(step, steps.getOrNull(index + 1)) as? ArrivalsResult.Arrivals
                    val next = result?.list?.firstOrNull()
                    mutableActive.update { it?.withArrival(next) }
                    // A stale answer can still show its minutes, but it doesn't move the step on.
                    if (next != null && !result.stale && next.isArriving(step)) {
                        handle(TripEvent.Arrivals(index, arriving = true))
                    }
                    delay(ARRIVALS_EVERY_MILLIS)
                }
            }
    }

    // Arrivals only help: a failure there must not stop following the trip.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun arrivalsOrNull(step: TripStep, next: TripStep?): ArrivalsResult? = try {
        arrivalsFor(step, next)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun handle(event: TripEvent) {
        val before = mutableActive.value?.progress
        mutableActive.update { it?.copy(progress = TripProgress.next(it.trip, it.progress, event)) }
        val after = mutableActive.value?.progress
        if (before?.stepIndex != after?.stepIndex ||
            before?.phase != after?.phase ||
            before?.lastStopPassed != after?.lastStopPassed
        ) {
            save()
        }
        if (after?.phase == Phase.ARRIVED) cancel()
    }

    private fun save() {
        val active = mutableActive.value ?: return
        val progress = active.progress
        when {
            active.practice != null -> Unit
            progress.phase == Phase.ARRIVED -> {
                checkpoints.clear()
                if (active.trip.source == TripSource.AD_HOC) scope.launch { forget(active.trip) }
            }
            else -> checkpoints.save(active.checkpoint())
        }
    }
}

// Waits with live arrivals: not another agency's (WaitOther), which WMATA doesn't know.
private fun ActiveTrip.waitingAt() = progress.stepIndex.takeIf {
    (progress.phase == Phase.WAIT || progress.phase == Phase.BOARD) && trip.steps[it] !is TripStep.WaitOther
}

/**
 * With [next] as the soonest arrival. On Get on, the bus or train the person was told to get on stays named until
 * another one is arriving: a later one, or none, would send them looking for the wrong sign. It's no longer said to
 * be arriving, since that isn't known.
 */
private fun ActiveTrip.withArrival(next: Arrival?): ActiveTrip {
    val boarding = nextArrival.takeIf { progress.phase == Phase.BOARD }
    val arriving = next != null && next.status != ArrivalStatus.MINUTES
    return copy(nextArrival = if (arriving || boarding == null) next else boarding.copy(status = ArrivalStatus.MINUTES))
}

private fun ActiveTrip.practiceArrival() = when (progress.phase) {
    Phase.WAIT -> Arrival("", "", 1, ArrivalStatus.MINUTES)
    Phase.BOARD -> Arrival("", "", 0, ArrivalStatus.ARRIVING)
    else -> null
}

private fun ActiveTrip.checkpoint() =
    TripCheckpoint(trip.id, progress.stepIndex, progress.phase, progress.lastStopPassed)

/** Rail says ARR or BRD; a bus counts as arriving at 1 minute or less. */
private fun Arrival.isArriving(step: TripStep) =
    status != ArrivalStatus.MINUTES || (step is TripStep.WaitBus && minutes <= 1)

/**
 * Live arrivals for a wait step. A bus wait that doesn't know where its bus is heading (a trip saved before that was
 * recorded) gets none, since the next bus could be going the other way: it moves on when the ride starts instead.
 * A train must reach the station where [next], the ride, gets off.
 */
suspend fun TransitArrivals.forStep(step: TripStep, next: TripStep?): ArrivalsResult? = when (step) {
    is TripStep.WaitBus -> step.headsign?.let { busArrivals(step.stop, step.route, it) }
    is TripStep.WaitRail -> railArrivals(step.station, step.line, (next as? TripStep.RideRail)?.exitAt ?: step.toward)
    else -> null
}
