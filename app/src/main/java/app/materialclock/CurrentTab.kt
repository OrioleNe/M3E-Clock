package app.materialclock

/** Tab đang mở, để MainActivity biết nên hiện cửa sổ nổi nào khi bấm Home. */
object CurrentTab { @Volatile var name: String = "" }
