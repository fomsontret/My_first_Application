package ru.netology.nmedia.error

open class AppError(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class NetworkError(cause: Throwable? = null) : AppError("Ошибка сети", cause)

class ApiError(val code: Int, message: String) : AppError("Ошибка API: $code $message")