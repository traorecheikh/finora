package com.finora.web.platform

/** Saves [text] as a file through the browser's download. */
fun downloadTextFile(fileName: String, text: String): Unit = js("""{
    const blob = new Blob([text], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url; a.download = fileName;
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 2000);
}""")

/** Opens the file picker; [onText] receives the chosen file's text. */
fun pickTextFile(onText: (String) -> Unit): Unit = js("""{
    const input = document.createElement('input');
    input.type = 'file'; input.accept = 'application/json,.json';
    input.onchange = () => {
        const file = input.files && input.files[0];
        if (!file) return;
        file.text().then((t) => onText(t));
    };
    input.click();
}""")

/** Asks the browser to keep this site's storage (Safari otherwise may clear it after weeks unused). */
fun requestPersistentStorage(): Unit = js("""{
    if (navigator.storage && navigator.storage.persist) navigator.storage.persist();
}""")

/** True when opened from the home screen (installed PWA). */
fun isInstalledApp(): Boolean = js("""
    (window.matchMedia && window.matchMedia('(display-mode: standalone)').matches) || window.navigator.standalone === true
""")

fun reloadPage(): Unit = js("location.reload()")
