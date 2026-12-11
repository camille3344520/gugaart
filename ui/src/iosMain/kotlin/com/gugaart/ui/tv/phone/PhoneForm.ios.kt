package com.gugaart.ui.tv.phone

/** iPhone / iPad 不是电视：不做。 */
actual fun startPhoneForm(page: () -> PhonePage, submit: suspend (PhoneForm) -> String?): PhoneFormHost? = null
