package heizige.kk.khatkit.exec

import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.hub.LoadedCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore

/**
 * 卡片并发闸门：同时运行的卡片数不超过 [maxConcurrent]。
 *
 * 幂等性由卡片自身负责（同一 args 重复执行应当安全），宿主只保证并发有上限。
 */
class CardRunManager(
    private val scope: CoroutineScope,
    private val maxConcurrent: Int = 2,
    private val execute: suspend (LoadedCard, Map<String, Any?>) -> EngineResult,
) {
    private val semaphore = Semaphore(maxConcurrent.coerceAtLeast(1))

    /** 提交并等待结果（AI tool / MCP 调用走这里）。 */
    suspend fun run(
        card: LoadedCard,
        args: Map<String, Any?>,
        execution: suspend (LoadedCard, Map<String, Any?>) -> EngineResult = execute,
    ): EngineResult = runTransient { execution(card, args) }

    /** Ephemeral scripts share the same cancellation context and compute permits as installed cards. */
    suspend fun runTransient(execution: suspend () -> EngineResult): EngineResult {
        val completion = CompletableDeferred<EngineResult>()
        val job = scope.launch(Dispatchers.Default) {
            val lease = ExecutionLease(semaphore, currentCoroutineContext().job)
            try {
                lease.acquire()
                withContext(Dispatchers.IO + CardRunContext.current.asContextElement(
                    CardRunContext(currentCoroutineContext().job, lease),
                )) {
                    val result = try {
                        execution()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        EngineResult.Err("CARD_RUN_CRASH", e.message ?: "unknown")
                    }
                    completion.complete(result)
                }
            } catch (e: CancellationException) {
                completion.complete(EngineResult.Err("CARD_CANCELLED", "已取消"))
                throw e
            } finally {
                lease.release()
            }
        }
        job.invokeOnCompletion { cause ->
            // A scope cancelled before launch must still complete the caller's wait.
            if (!completion.isCompleted) completion.complete(
                EngineResult.Err("CARD_CANCELLED", cause?.message ?: "已取消"),
            )
        }
        try {
            return completion.await()
        } finally {
            // A caller may leave while queued or during execution; do not keep
            // running a card whose result no longer has an owner.
            job.cancel()
        }
    }
}
