package com.finora.app.core.ai

/** Error carrying a short French message that can be shown to the user as-is. */
class AssistantException(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

object AssistantMessages {
    const val UNAVAILABLE = "L'assistant IA n'est pas disponible dans cette version de l'application."
    const val CONSENT_REQUIRED = "Autorisez d'abord l'envoi de vos données à l'assistant IA."
    const val OFFLINE = "Pas de connexion Internet. Vérifiez votre connexion, puis réessayez."
    const val TIMEOUT = "L'assistant met trop de temps à répondre. Réessayez dans un moment."
    const val ACCESS_DENIED = "L'assistant IA est momentanément indisponible."
    const val RATE_LIMITED = "L'assistant est très sollicité. Réessayez dans quelques instants."
    const val SERVER = "Le service IA ne répond pas. Réessayez plus tard."
    const val BLOCKED = "Je ne peux pas répondre à cette demande."
    const val GENERIC = "Une erreur s'est produite avec l'assistant. Réessayez dans un moment."
}
