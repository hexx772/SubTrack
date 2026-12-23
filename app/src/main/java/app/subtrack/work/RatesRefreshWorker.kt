package app.subtrack.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.subtrack.appContainer
import app.subtrack.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException

class RatesRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val refreshed = try {
            applicationContext.appContainer.ratesRepository.refresh().isSuccess
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (refreshed) {
            WidgetUpdater.requestUpdate(applicationContext)
            return Result.success()
        }
        // Up to MAX_ATTEMPTS runs in total, then give up until the next periodic run.
        return if (runAttemptCount < MAX_ATTEMPTS - 1) Result.retry() else Result.success()
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
