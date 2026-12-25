package com.google.common.util.concurrent

import java.util.concurrent.Executor

/** Something that will be there later; here it already is. */
class ListenableFuture<T>(private val value: T) {
    fun get() = value
    fun addListener(listener: Runnable, executor: Executor) = executor.execute(listener)
}
