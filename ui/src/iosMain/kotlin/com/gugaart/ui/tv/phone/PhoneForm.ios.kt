package com.gugaart.ui.tv.phone


actual fun startPhoneForm(page: () -> PhonePage, submit: suspend (PhoneForm) -> String?): PhoneFormHost? = null
