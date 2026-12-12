package com.finora.app.core.ai

/**
 * One wording for the AI consent, wherever it is asked (assistant, Réglages), so the person
 * reads the same promise twice. Matches what [GeminiService] actually receives: summary
 * figures and the question, never the list of operations.
 */
object AiConsentCopy {
    const val TITLE = "Partager vos chiffres avec l'assistant ?"
    const val BODY = "Pour vous répondre, Finora envoie à Google Gemini votre question et quelques totaux " +
        "(solde, marge, projection). Jamais le détail de vos opérations. Vous pouvez arrêter à tout moment dans Réglages."
    const val SETTING_SUPPORTING = "Envoie votre question et quelques totaux à Google Gemini"
    const val ACCEPT = "Accepter"
    const val DECLINE = "Pas maintenant"
}
