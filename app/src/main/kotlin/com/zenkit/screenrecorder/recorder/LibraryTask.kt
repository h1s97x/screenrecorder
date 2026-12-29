package com.zenkit.screenrecorder.recorder

import kotlinx.coroutines.CancellationException

/**
 * 执行录屏库异步操作：普通异常交给 [onError] 返回兜底结果；
 * 协程取消（CancellationException）继续向上抛出，避免被取消的旧请求把过期结果或错误写回界面状态。
 */
internal inline fun <T> runLibraryTask(onError: () -> T, block: () -> T): T =
    try {
        block()
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        onError()
    }
