package phone3dmouse

import java.util.Locale

/** Windowsの表示言語が日本語なら日本語、それ以外は英語で表示する。 */
fun tr(ja: String, en: String): String = if (Locale.getDefault().language == "ja") ja else en
