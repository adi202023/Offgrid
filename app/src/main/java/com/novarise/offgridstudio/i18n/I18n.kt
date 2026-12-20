package com.novarise.offgridstudio.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The three languages the whole app speaks: on screen, by voice, and in what it understands. */
enum class Lang(val tag: String, val speech: String, val native: String) {
    EN("en", "en-IN", "English"),
    HI("hi", "hi-IN", "हिंदी"),
    KN("kn", "kn-IN", "ಕನ್ನಡ");

    companion object {
        fun of(tag: String?) = entries.firstOrNull { it.tag == tag } ?: EN
    }
}

object I18n {
    /** Read while drawing, so every screen redraws in the new language the moment it changes. */
    var lang by mutableStateOf(Lang.EN)
        private set

    fun load(ctx: Context) {
        lang = Lang.of(ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("lang", null))
    }

    fun set(ctx: Context, l: Lang) {
        lang = l
        ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("lang", l.tag).apply()
    }

    /** For tests and previews. */
    fun use(l: Lang) { lang = l }
}

/**
 * The text in the chosen language. English is the key, so screens stay readable in code.
 * Sentences with values in them ("Delete Tailor Orders?") are matched by pattern, and the values
 * are translated too when they are known words (an app or column name).
 */
private val BULLET = Regex("^([•·–+-]\\s+)(.+)$", RegexOption.DOT_MATCHES_ALL)

fun tr(en: String): String {
    val l = I18n.lang
    if (l == Lang.EN || en.isBlank()) return en
    // A bullet or dash in front is layout, not words: "•  Reminder 1 day(s) before Due" is the reminder line.
    BULLET.matchEntire(en)?.let { m -> return digits(m.groupValues[1] + Dict.translate(m.groupValues[2], l), l) }
    return digits(Dict.translate(en, l), l)
}

/**
 * 0-9 in the script of the language: २०२६ in Hindi, ೨೦೨೬ in Kannada. Each digit stays one character,
 * so styled text keeps its spans. Typing fields keep 0-9; the app reads every script's digits back.
 */
fun digits(s: String, l: Lang = I18n.lang): String {
    val zero = when (l) { Lang.EN -> return s; Lang.HI -> '\u0966'; Lang.KN -> '\u0CE6' }
    if (s.none { it in '0'..'9' }) return s
    val out = CharArray(s.length) { i -> val c = s[i]; if (c in '0'..'9') zero + (c - '0') else c }
    return String(out)
}

/** The same, for styled text. */
fun digits(s: androidx.compose.ui.text.AnnotatedString, l: Lang = I18n.lang): androidx.compose.ui.text.AnnotatedString {
    val t = digits(s.text, l)
    if (t == s.text) return s
    return androidx.compose.ui.text.AnnotatedString(t, s.spanStyles, s.paragraphStyles)
}

internal object Dict {
    private class Pattern(val regex: Regex, val literal: Int, val out: Array<String>)

    private val exact = HashMap<String, Array<String>>()
    private val lower = HashMap<String, Array<String>>()
    private val patterns = ArrayList<Pattern>()
    /** Single words and short phrases that app names are made of, for names no table has whole. */
    private val words = HashMap<String, Array<String>>()
    private val cache = Array(Lang.entries.size) { HashMap<String, String>() }

    init {
        (TABLE + "\n" + TABLE2 + "\n" + TABLE3 + "\n" + TABLE4).lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
            val parts = line.split(" | ").map { it.replace("\\n", "\n") }
            require(parts.size == 3) { "Bad dictionary line: $line" }
            val (en, hi, kn) = parts
            val out = arrayOf(en, hi, kn)
            if (en.contains("{}")) {
                val bits = en.split("{}")
                val rx = bits.joinToString("(.+?)", prefix = "^", postfix = "$") { Regex.escape(it) }
                patterns += Pattern(Regex(rx, RegexOption.DOT_MATCHES_ALL), bits.sumOf { it.length }, out)
            } else {
                exact[en] = out
                lower[en.lowercase()] = out
            }
        }
        patterns.sortByDescending { it.literal }
        WORDS.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
            val p = line.split(" | ")
            require(p.size == 3) { "Bad word line: $line" }
            words[p[0].lowercase()] = arrayOf(p[0], p[1], p[2])
        }
    }

    fun translate(s: String, l: Lang, depth: Int = 0): String {
        val c = cache[l.ordinal]
        c[s]?.let { return it }
        val r = find(s, l, depth)
        if (c.size > 4000) c.clear()
        c[s] = r
        return r
    }

    private fun find(s: String, l: Lang, depth: Int): String {
        val trimmed = s.trim()
        if (trimmed.length != s.length) {
            val lead = s.substring(0, s.indexOf(trimmed))
            return lead + translate(trimmed, l, depth) + s.substring(lead.length + trimmed.length)
        }
        (exact[s] ?: lower[s.lowercase()])?.let { return it[l.ordinal] }
        // A list of names, "Sale amount, Expenses, GST %, Profit, …": each name on its own, however long the list.
        if (s.contains(", ")) {
            val items = s.split(", ")
            if (items.size > 2 && items.all { it.isNotBlank() && (exact[it] ?: lower[it.lowercase()]) != null })
                return items.joinToString(", ") { (exact[it] ?: lower[it.lowercase()])!![l.ordinal] }
        }
        if (depth > 3) return s
        for (p in patterns) {
            val m = p.regex.matchEntire(s) ?: continue
            val args = m.groupValues.drop(1).map { a -> if (a.any { it.isLetter() }) translate(a, l, depth + 1) else a }
            return fill(p.out[l.ordinal], args)
        }
        return byWord(s, l) ?: s
    }

    private val NAME = Regex("^[A-Za-z0-9&:'./ -]+$")

    /**
     * A made-up app name, "Gym Members", "Pet Clinic Patients": word by word, longest known phrase first.
     * Only when every word is known, so a person's or shop's own name ("Sharma Bakery") is never half changed.
     */
    private fun byWord(s: String, l: Lang): String? {
        if (!NAME.matches(s)) return null
        val toks = s.split(" ").filter { it.isNotEmpty() }
        if (toks.size > 6 || toks.none { t -> t.any { it.isLetter() } }) return null
        val out = ArrayList<String>()
        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            if (t.none { it.isLetter() }) { out += t; i++; continue }
            var hit: Array<String>? = null
            var n = minOf(3, toks.size - i)
            while (n > 0) {
                val k = toks.subList(i, i + n).joinToString(" ").lowercase()
                hit = words[k] ?: lower[k]?.takeIf { n > 1 || k.length > 2 }
                if (hit != null) break
                n--
            }
            if (hit == null) return null
            out += hit[l.ordinal]; i += n
        }
        return out.joinToString(" ")
    }

    /** Puts values into a translation: "{}" in order, or "{1}", "{2}" where the language orders them differently. */
    private fun fill(template: String, args: List<String>): String {
        if (template.contains("{1}")) {
            var out = template
            args.forEachIndexed { i, a -> out = out.replace("{${i + 1}}", a) }
            return out
        }
        val sb = StringBuilder()
        var i = 0
        var from = 0
        while (true) {
            val at = template.indexOf("{}", from)
            if (at < 0) { sb.append(template, from, template.length); break }
            sb.append(template, from, at).append(args.getOrElse(i++) { "" })
            from = at + 2
        }
        return sb.toString()
    }

    /** English | हिंदी | ಕನ್ನಡ. "{}" holds a value; "{1}" "{2}" when the order changes. */
    private const val TABLE = """
# --- everywhere
Back | वापस | ಹಿಂದೆ
Cancel | रद्द करें | ರದ್ದುಮಾಡಿ
Delete | हटाएँ | ಅಳಿಸಿ
Keep | रहने दें | ಇರಲಿ
Undo | वापस लें | ರದ್ದುಗೊಳಿಸಿ
Save | सेव करें | ಉಳಿಸಿ
Remove | हटाएँ | ತೆಗೆದುಹಾಕಿ
Change | बदलें | ಬದಲಿಸಿ
Link | जोड़ें | ಜೋಡಿಸಿ
Set | सेट करें | ಹೊಂದಿಸಿ
Send | भेजें | ಕಳುಹಿಸಿ
More | और | ಇನ್ನಷ್ಟು
Add | जोड़ें | ಸೇರಿಸಿ
Stop | रोकें | ನಿಲ್ಲಿಸಿ
Speak | बोलें | ಮಾತನಾಡಿ
Rename | नाम बदलें | ಹೆಸರು ಬದಲಿಸಿ
Ready | तैयार | ಸಿದ್ಧ
Locked | लॉक है | ಲಾಕ್ ಆಗಿದೆ
Torch | टॉर्च | ಟಾರ್ಚ್
Search | खोजें | ಹುಡುಕಿ
No internet needed | इंटरनेट की ज़रूरत नहीं | ಇಂಟರ್ನೆಟ್ ಬೇಕಿಲ್ಲ
Language | भाषा | ಭಾಷೆ
English | अंग्रेज़ी | ಇಂಗ್ಲಿಷ್
Hindi | हिंदी | ಹಿಂದಿ
Kannada | कन्नड़ | ಕನ್ನಡ
•  {} | •  {} | •  {}
{} * | {} * | {} *

# --- home
Phone check | फ़ोन जाँच | ಫೋನ್ ಪರಿಶೀಲನೆ
Your register,\nnow an app. | आपका रजिस्टर,\nअब एक ऐप। | ನಿಮ್ಮ ರಿಜಿಸ್ಟರ್,\nಈಗ ಒಂದು ಆ್ಯಪ್.
Say what you keep track of, or scan the book you already write in. Everything stays on this phone. | बताइए आप किसका हिसाब रखते हैं, या अपनी लिखी हुई बही स्कैन कीजिए। सब कुछ इसी फ़ोन पर रहता है। | ನೀವು ಯಾವುದರ ಲೆಕ್ಕ ಇಡುತ್ತೀರಿ ಎಂದು ಹೇಳಿ, ಅಥವಾ ನೀವು ಬರೆಯುವ ಪುಸ್ತಕವನ್ನೇ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ. ಎಲ್ಲವೂ ಈ ಫೋನಿನಲ್ಲೇ ಇರುತ್ತದೆ.
Your apps | आपके ऐप | ನಿಮ್ಮ ಆ್ಯಪ್‌ಗಳು
No apps yet | अभी कोई ऐप नहीं | ಇನ್ನೂ ಯಾವುದೇ ಆ್ಯಪ್ ಇಲ್ಲ
Each app you make gets a line here, with its total and what's due next. | आपका हर ऐप यहाँ एक लाइन में दिखेगा, उसके कुल और अगली बाकी तारीख के साथ। | ನೀವು ಮಾಡುವ ಪ್ರತಿ ಆ್ಯಪ್ ಇಲ್ಲಿ ಒಂದು ಸಾಲಿನಲ್ಲಿ ಕಾಣಿಸುತ್ತದೆ, ಅದರ ಒಟ್ಟು ಮತ್ತು ಮುಂದಿನ ಬಾಕಿ ದಿನದೊಂದಿಗೆ.
Delete {}? | {} हटाएँ? | {} ಅಳಿಸಬೇಕೆ?
This removes the app and its 1 entry from this phone. It can't be undone. | यह ऐप और उसकी 1 एंट्री इस फ़ोन से हट जाएगी। इसे वापस नहीं लाया जा सकता। | ಇದು ಆ್ಯಪ್ ಮತ್ತು ಅದರ 1 ನಮೂದನ್ನು ಈ ಫೋನಿನಿಂದ ತೆಗೆದುಹಾಕುತ್ತದೆ. ಇದನ್ನು ಹಿಂಪಡೆಯಲು ಆಗುವುದಿಲ್ಲ.
This removes the app and its {} entries from this phone. It can't be undone. | यह ऐप और उसकी {} एंट्री इस फ़ोन से हट जाएँगी। इसे वापस नहीं लाया जा सकता। | ಇದು ಆ್ಯಪ್ ಮತ್ತು ಅದರ {} ನಮೂದುಗಳನ್ನು ಈ ಫೋನಿನಿಂದ ತೆಗೆದುಹಾಕುತ್ತದೆ. ಇದನ್ನು ಹಿಂಪಡೆಯಲು ಆಗುವುದಿಲ್ಲ.
{} deleted | {} हटा दिया | {} ಅಳಿಸಲಾಗಿದೆ
Say it | बोलिए | ಹೇಳಿ
Tell it what you keep track of, in English, Hindi or Kannada | हिंदी, अंग्रेज़ी या कन्नड़ में बताइए आप किसका हिसाब रखते हैं | ಕನ್ನಡ, ಹಿಂದಿ ಅಥವಾ ಇಂಗ್ಲಿಷ್‌ನಲ್ಲಿ ನೀವು ಯಾವುದರ ಲೆಕ್ಕ ಇಡುತ್ತೀರಿ ಎಂದು ಹೇಳಿ
Scan your register | अपना रजिस्टर स्कैन करें | ನಿಮ್ಮ ರಿಜಿಸ್ಟರ್ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ
Old entries come in, checked against the total written on the page | पुरानी एंट्री आ जाती हैं, पन्ने पर लिखे कुल से मिलाकर | ಹಳೆಯ ನಮೂದುಗಳು ಬರುತ್ತವೆ, ಪುಟದಲ್ಲಿ ಬರೆದ ಒಟ್ಟಿನೊಂದಿಗೆ ಹೋಲಿಸಿ
1 entry | 1 एंट्री | 1 ನಮೂದು
Admission date | दाखिले की तारीख | ಪ್ರವೇಶ ದಿನಾಂಕ
Balls | गेंदें | ಎಸೆತಗಳು
Block | ब्लॉक | ಬ್ಲಾಕ್
Borrower | उधार लेने वाला | ಸಾಲ ಪಡೆದವರು
Brand | ब्रांड | ಬ್ರಾಂಡ್
Breakfast | नाश्ता | ಉಪಾಹಾರ
Bunches | गुच्छे | ಗೊಂಚಲುಗಳು
Calories | कैलोरी | ಕ್ಯಾಲೊರಿ
Cans | कैन | ಕ್ಯಾನ್‌ಗಳು
Category | श्रेणी | ವರ್ಗ
Check time | जाँच का समय | ಪರಿಶೀಲನೆ ಸಮಯ
Cow | गाय | ಹಸು
Current reading | अभी की रीडिंग | ಈಗಿನ ರೀಡಿಂಗ್
Days | दिन | ದಿನಗಳು
Dinner | रात का खाना | ರಾತ್ರಿ ಊಟ
Doctor | डॉक्टर | ವೈದ್ಯರು
Dog | कुत्ता | ನಾಯಿ
Donor | दानदाता | ದಾನಿ
EMI a month | हर महीने की EMI | ತಿಂಗಳ EMI
Evening litres | शाम के लीटर | ಸಂಜೆಯ ಲೀಟರ್
Evening reading | शाम की रीडिंग | ಸಂಜೆಯ ರೀಡಿಂಗ್
Finder | पाने वाला | ಸಿಕ್ಕವರು
Fours | चौके | ಬೌಂಡರಿಗಳು
Gender | लिंग | ಲಿಂಗ
Goal | लक्ष्य | ಗುರಿ
Harvest date | कटाई की तारीख | ಕೊಯ್ಲಿನ ದಿನಾಂಕ
House number | मकान नंबर | ಮನೆ ಸಂಖ್ಯೆ
Imei number | IMEI नंबर | IMEI ಸಂಖ್ಯೆ
Interest % a year | ब्याज % सालाना | ವಾರ್ಷಿಕ ಬಡ್ಡಿ %
Interest rate | ब्याज दर | ಬಡ್ಡಿ ದರ
Joining date | जुड़ने की तारीख | ಸೇರಿದ ದಿನಾಂಕ
Lunch | दोपहर का खाना | ಮಧ್ಯಾಹ್ನದ ಊಟ
Months | महीने | ತಿಂಗಳುಗಳು
Morning litres | सुबह के लीटर | ಬೆಳಗಿನ ಲೀಟರ್
Morning reading | सुबह की रीडिंग | ಬೆಳಗಿನ ರೀಡಿಂಗ್
Net | शुद्ध | ನಿವ್ವಳ
Next due | अगली बारी | ಮುಂದಿನ ಬಾಕಿ ದಿನ
Next service date | अगली सर्विस की तारीख | ಮುಂದಿನ ಸರ್ವಿಸ್ ದಿನಾಂಕ
Next vaccine | अगला टीका | ಮುಂದಿನ ಲಸಿಕೆ
Odometer | ओडोमीटर | ಓಡೋಮೀಟರ್
Out time | बाहर जाने का समय | ಹೊರಹೋದ ಸಮಯ
Owner | मालिक | ಮಾಲೀಕರು
Owner name | मालिक का नाम | ಮಾಲೀಕರ ಹೆಸರು
Pan number | PAN नंबर | PAN ಸಂಖ್ಯೆ
People | लोग | ಜನರು
Percentage | प्रतिशत | ಶೇಕಡಾ
Plan type | प्लान का प्रकार | ಪ್ಲಾನ್ ಪ್ರಕಾರ
Player | खिलाड़ी | ಆಟಗಾರ
Previous reading | पिछली रीडिंग | ಹಿಂದಿನ ರೀಡಿಂಗ್
Quintal | क्विंटल | ಕ್ವಿಂಟಾಲ್
Rate | दर | ದರ
Receipt number | रसीद नंबर | ರಸೀದಿ ಸಂಖ್ಯೆ
Return date | लौटाने की तारीख | ಹಿಂತಿರುಗಿಸುವ ದಿನಾಂಕ
Runs | रन | ರನ್‌ಗಳು
Share per person | हर व्यक्ति का हिस्सा | ಪ್ರತಿ ವ್ಯಕ್ತಿಯ ಪಾಲು
Sixes | छक्के | ಸಿಕ್ಸರ್‌ಗಳು
Skills | हुनर | ಕೌಶಲ್ಯಗಳು
Sowing date | बुवाई की तारीख | ಬಿತ್ತನೆ ದಿನಾಂಕ
Species | प्रजाति | ಜಾತಿ
Strike rate | स्ट्राइक रेट | ಸ್ಟ್ರೈಕ್ ರೇಟ್
Table number | टेबल नंबर | ಟೇಬಲ್ ಸಂಖ್ಯೆ
Total litres | कुल लीटर | ಒಟ್ಟು ಲೀಟರ್
Units used | इस्तेमाल यूनिट | ಬಳಸಿದ ಯೂನಿಟ್
Recently used | हाल में इस्तेमाल | ಇತ್ತೀಚೆಗೆ ಬಳಸಿದ್ದು
A to Z | अ से ज्ञ | ಅ ಇಂದ ಳ
Search apps | ऐप खोजें | ಆ್ಯಪ್ ಹುಡುಕಿ
just now | अभी-अभी | ಈಗಷ್ಟೇ
{}m ago | {} मिनट पहले | {} ನಿಮಿಷದ ಹಿಂದೆ
{}h ago | {} घंटे पहले | {} ಗಂಟೆಯ ಹಿಂದೆ
{}d ago | {} दिन पहले | {} ದಿನದ ಹಿಂದೆ
Yesterday | कल | ನಿನ್ನೆ
{} low stock | {} का स्टॉक कम | {} ಸ್ಟಾಕ್ ಕಡಿಮೆ
{} overdue | {} बाकी, तारीख निकल गई | {} ಬಾಕಿ, ದಿನಾಂಕ ಮೀರಿದೆ
Fix the words | शब्द ठीक करें | ಪದಗಳನ್ನು ಸರಿಪಡಿಸಿ
Done, build it | हो गया, ऐप बनाओ | ಮುಗಿದಿದೆ, ಆ್ಯಪ್ ಮಾಡಿ
Take your time, short pauses are fine. Stop for a few seconds when done, or tap Done. | आराम से बोलिए, बीच में रुकना ठीक है। पूरा होने पर कुछ सेकंड चुप रहें, या "हो गया" दबाएँ। | ನಿಧಾನವಾಗಿ ಹೇಳಿ, ಸಣ್ಣ ವಿರಾಮಗಳು ಪರವಾಗಿಲ್ಲ. ಮುಗಿದ ಮೇಲೆ ಕೆಲವು ಸೆಕೆಂಡ್ ಸುಮ್ಮನಿರಿ, ಅಥವಾ "ಮುಗಿದಿದೆ" ಒತ್ತಿ.
Latest: {} | नई: {} | ಇತ್ತೀಚಿನದು: {}
Up to date | सब अपडेट है | ಎಲ್ಲಾ ನವೀಕೃತ
Tap to open | खोलने के लिए दबाएँ | ತೆರೆಯಲು ಒತ್ತಿ
{} entries | {} एंट्री | {} ನಮೂದುಗಳು
{}, from a register page | {}, रजिस्टर के पन्ने से | {}, ರಿಜಿಸ್ಟರ್ ಪುಟದಿಂದ
{}, made by voice | {}, आवाज़ से बना | {}, ಧ್ವನಿಯಿಂದ ಮಾಡಿದ್ದು
Sound trigger | आवाज़ ट्रिगर | ಧ್ವನಿ ಟ್ರಿಗರ್
{} still open | {} — अभी खुला | {} — ಇನ್ನೂ ಬಾಕಿ
Due today | आज देना है | ಇಂದು ಕೊನೆಯ ದಿನ
Due tomorrow | कल देना है | ನಾಳೆ ಕೊನೆಯ ದಿನ
Due in {} days | {} दिन में देना है | {} ದಿನಗಳಲ್ಲಿ ಕೊನೆಯ ದಿನ
1 day late | 1 दिन की देरी | 1 ದಿನ ತಡ
{} days late | {} दिन की देरी | {} ದಿನ ತಡ
{}, {} | {}, {} | {}, {}
What Offgrid Studio can use on this phone, right now. | इस फ़ोन पर Offgrid Studio अभी क्या-क्या इस्तेमाल कर सकता है। | ಈ ಫೋನಿನಲ್ಲಿ Offgrid Studio ಈಗ ಏನನ್ನು ಬಳಸಬಹುದು.
No internet | इंटरनेट नहीं | ಇಂಟರ್ನೆಟ್ ಇಲ್ಲ
This app has no internet permission at all | इस ऐप के पास इंटरनेट की अनुमति ही नहीं है | ಈ ಆ್ಯಪ್‌ಗೆ ಇಂಟರ್ನೆಟ್ ಅನುಮತಿಯೇ ಇಲ್ಲ
Internet permission found | इंटरनेट की अनुमति मिली | ಇಂಟರ್ನೆಟ್ ಅನುಮತಿ ಕಂಡುಬಂದಿದೆ
Reading handwriting | लिखावट पढ़ना | ಕೈಬರಹ ಓದುವುದು
Built into the app (Latin and Devanagari) | ऐप में ही (अंग्रेज़ी और देवनागरी) | ಆ್ಯಪ್‌ನಲ್ಲೇ ಇದೆ (ಇಂಗ್ಲಿಷ್ ಮತ್ತು ದೇವನಾಗರಿ)
Understanding speech | बोली समझना | ಮಾತು ಅರ್ಥಮಾಡಿಕೊಳ್ಳುವುದು
On-device recogniser ready | फ़ोन में पहचानने वाला तैयार | ಫೋನಿನಲ್ಲೇ ಗುರುತಿಸುವಿಕೆ ಸಿದ್ಧ
System recogniser, offline pack preferred | सिस्टम का पहचानने वाला, ऑफ़लाइन पैक पहले | ಸಿಸ್ಟಮ್ ಗುರುತಿಸುವಿಕೆ, ಆಫ್‌ಲೈನ್ ಪ್ಯಾಕ್‌ಗೆ ಆದ್ಯತೆ
No recogniser — type requests instead | पहचानने वाला नहीं — लिखकर बताइए | ಗುರುತಿಸುವಿಕೆ ಇಲ್ಲ — ಟೈಪ್ ಮಾಡಿ
NFC tags | NFC टैग | NFC ಟ್ಯಾಗ್‌ಗಳು
Turned off in Settings | सेटिंग्स में बंद है | ಸೆಟ್ಟಿಂಗ್ಸ್‌ನಲ್ಲಿ ಆಫ್ ಆಗಿದೆ
This phone has no NFC | इस फ़ोन में NFC नहीं है | ಈ ಫೋನಿನಲ್ಲಿ NFC ಇಲ್ಲ
Fingerprint lock | फ़िंगरप्रिंट लॉक | ಬೆರಳಚ್ಚು ಲಾಕ್
Offline speech packs | ऑफ़लाइन बोली पैक | ಆಫ್‌ಲೈನ್ ಮಾತಿನ ಪ್ಯಾಕ್‌ಗಳು
Checking… | जाँच रहे हैं… | ಪರಿಶೀಲಿಸಲಾಗುತ್ತಿದೆ…
All three on this phone: {} | तीनों इस फ़ोन पर हैं: {} | ಮೂರೂ ಈ ಫೋನಿನಲ್ಲಿವೆ: {}
On this phone: {}. Missing: {} | इस फ़ोन पर: {1}। नहीं हैं: {2} | ಈ ಫೋನಿನಲ್ಲಿ: {1}. ಇಲ್ಲ: {2}
Missing: {} | नहीं हैं: {} | ಇಲ್ಲ: {}
Download the missing packs | बाकी पैक डाउनलोड करें | ಉಳಿದ ಪ್ಯಾಕ್‌ಗಳನ್ನು ಡೌನ್‌ಲೋಡ್ ಮಾಡಿ
The phone is downloading {}. It needs the internet once; after that it works offline. | फ़ोन {} डाउनलोड कर रहा है। एक बार इंटरनेट चाहिए; उसके बाद बिना इंटरनेट चलेगा। | ಫೋನ್ {} ಡೌನ್‌ಲೋಡ್ ಮಾಡುತ್ತಿದೆ. ಒಮ್ಮೆ ಇಂಟರ್ನೆಟ್ ಬೇಕು; ನಂತರ ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಕೆಲಸ ಮಾಡುತ್ತದೆ.
Built into the app (English, Hindi and Kannada script) | ऐप में ही (अंग्रेज़ी, हिंदी और कन्नड़ लिपि) | ಆ್ಯಪ್‌ನಲ್ಲೇ ಇದೆ (ಇಂಗ್ಲಿಷ್, ಹಿಂದಿ ಮತ್ತು ಕನ್ನಡ ಲಿಪಿ)
Downloading: {} | डाउनलोड हो रहा है: {} | ಡೌನ್‌ಲೋಡ್ ಆಗುತ್ತಿದೆ: {}
This phone has no offline pack for {}. Speaking it needs the internet; typing it works offline. | इस फ़ोन में {} का ऑफ़लाइन पैक नहीं है। बोलने के लिए इंटरनेट चाहिए; लिखकर बिना इंटरनेट काम करता है। | ಈ ಫೋನಿನಲ್ಲಿ {} ಆಫ್‌ಲೈನ್ ಪ್ಯಾಕ್ ಇಲ್ಲ. ಮಾತನಾಡಲು ಇಂಟರ್ನೆಟ್ ಬೇಕು; ಟೈಪ್ ಮಾಡಿದರೆ ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಕೆಲಸ ಮಾಡುತ್ತದೆ.
Using the phone's speech service | फ़ोन की बोली पहचान सेवा इस्तेमाल हो रही है | ಫೋನಿನ ಮಾತು ಗುರುತಿಸುವ ಸೇವೆ ಬಳಸಲಾಗುತ್ತಿದೆ
An entry | एक एंट्री | ಒಂದು ನಮೂದು
App language | ऐप की भाषा | ಆ್ಯಪ್ ಭಾಷೆ

# --- say it
You said | आपने कहा | ನೀವು ಹೇಳಿದ್ದು
Allow the microphone to speak requests, or type them instead. | बोलकर बताने के लिए माइक की अनुमति दें, या लिखकर बताइए। | ಮಾತನಾಡಿ ಹೇಳಲು ಮೈಕ್ ಅನುಮತಿಸಿ, ಅಥವಾ ಟೈಪ್ ಮಾಡಿ.
Change {} | {} बदलें | {} ಬದಲಿಸಿ
What should change? | क्या बदलना है? | ಏನು ಬದಲಾಗಬೇಕು?
What do you want to keep track of? | आप किसका हिसाब रखना चाहते हैं? | ನೀವು ಯಾವುದರ ಲೆಕ್ಕ ಇಡಬೇಕು?
What do you want\nto keep track of? | आप किसका हिसाब\nरखना चाहते हैं? | ನೀವು ಯಾವುದರ\nಲೆಕ್ಕ ಇಡಬೇಕು?
No {} column to remove, the columns stay as they are | हटाने के लिए {} कॉलम नहीं है, कॉलम जैसे हैं वैसे रहेंगे | ತೆಗೆಯಲು {} ಕಾಲಮ್ ಇಲ್ಲ, ಕಾಲಮ್‌ಗಳು ಹಾಗೆಯೇ ಇರುತ್ತವೆ
Your 1 entry stays as it is. You'll see the change before it's made. | आपकी 1 एंट्री जैसी है वैसी रहेगी। बदलाव से पहले आप उसे देख पाएँगे। | ನಿಮ್ಮ 1 ನಮೂದು ಹಾಗೆಯೇ ಇರುತ್ತದೆ. ಬದಲಾವಣೆಗೆ ಮೊದಲು ನೀವು ಅದನ್ನು ನೋಡುತ್ತೀರಿ.
Your {} entries stay as they are. You'll see the change before it's made. | आपकी {} एंट्री जैसी हैं वैसी रहेंगी। बदलाव से पहले आप उसे देख पाएँगे। | ನಿಮ್ಮ {} ನಮೂದುಗಳು ಹಾಗೆಯೇ ಇರುತ್ತವೆ. ಬದಲಾವಣೆಗೆ ಮೊದಲು ನೀವು ಅದನ್ನು ನೋಡುತ್ತೀರಿ.
Say it the way you'd tell a helper. The app is built on this phone. | जैसे किसी सहायक को बताते हैं, वैसे बोलिए। ऐप इसी फ़ोन पर बनता है। | ಸಹಾಯಕರಿಗೆ ಹೇಳುವಂತೆ ಹೇಳಿ. ಆ್ಯಪ್ ಈ ಫೋನಿನಲ್ಲೇ ತಯಾರಾಗುತ್ತದೆ.
Tap the mic and speak | माइक दबाएँ और बोलें | ಮೈಕ್ ಒತ್ತಿ ಮಾತನಾಡಿ
Listening | सुन रहा है | ಕೇಳುತ್ತಿದೆ
Anything more? Keep talking, or tap the mic to finish. | और कुछ? बोलते रहिए, या ख़त्म करने के लिए माइक दबाएँ। | ಇನ್ನೇನಾದರೂ? ಮಾತನಾಡುತ್ತಿರಿ, ಅಥವಾ ಮುಗಿಸಲು ಮೈಕ್ ಒತ್ತಿ.
Go on: what is the app for? | बोलते रहिए: ऐप किस चीज़ के लिए है? | ಮುಂದುವರಿಸಿ: ಆ್ಯಪ್ ಯಾವುದಕ್ಕಾಗಿ?
Recognised on this phone | इसी फ़ोन पर पहचाना गया | ಈ ಫೋನಿನಲ್ಲೇ ಗುರುತಿಸಲಾಗುತ್ತಿದೆ
Using the phone's offline speech pack | फ़ोन का ऑफ़लाइन बोली पैक इस्तेमाल हो रहा है | ಫೋನಿನ ಆಫ್‌ಲೈನ್ ಮಾತಿನ ಪ್ಯಾಕ್ ಬಳಸಲಾಗುತ್ತಿದೆ
Get the offline {} pack | ऑफ़लाइन {} पैक लें | ಆಫ್‌ಲೈನ್ {} ಪ್ಯಾಕ್ ಪಡೆಯಿರಿ
The phone is downloading the speech pack. Try again in a minute. | फ़ोन बोली पैक डाउनलोड कर रहा है। एक मिनट बाद फिर कोशिश करें। | ಫೋನ್ ಮಾತಿನ ಪ್ಯಾಕ್ ಡೌನ್‌ಲೋಡ್ ಮಾಡುತ್ತಿದೆ. ಒಂದು ನಿಮಿಷದ ನಂತರ ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.
Open Settings › Google › Voice › Offline speech recognition to add the language. | भाषा जोड़ने के लिए Settings › Google › Voice › Offline speech recognition खोलें। | ಭಾಷೆ ಸೇರಿಸಲು Settings › Google › Voice › Offline speech recognition ತೆರೆಯಿರಿ.
Try saying | ऐसे बोलकर देखें | ಹೀಗೆ ಹೇಳಿ ನೋಡಿ
Try again | फिर कोशिश करें | ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ
Say again | फिर से बोलें | ಮತ್ತೆ ಹೇಳಿ
Build this app | यह ऐप बनाएँ | ಈ ಆ್ಯಪ್ ಮಾಡಿ
Make the change | बदलाव करें | ಬದಲಾವಣೆ ಮಾಡಿ
e.g. add a phone number column | जैसे: फ़ोन नंबर का कॉलम जोड़ो | ಉದಾ: ಫೋನ್ ನಂಬರ್ ಕಾಲಮ್ ಸೇರಿಸಿ
e.g. an app for my tailoring orders | जैसे: सिलाई के ऑर्डर के लिए ऐप बनाओ | ಉದಾ: ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಆ್ಯಪ್ ಮಾಡಿ
Type instead | लिखकर बताएँ | ಟೈಪ್ ಮಾಡಿ
The app I'll build | जो ऐप बनेगा | ನಾನು ಮಾಡುವ ಆ್ಯಪ್
Made from your words. Tap the name to change it. | आपके शब्दों से बना। नाम बदलने के लिए उस पर टैप करें। | ನಿಮ್ಮ ಮಾತುಗಳಿಂದ ಮಾಡಿದ್ದು. ಹೆಸರು ಬದಲಿಸಲು ಅದರ ಮೇಲೆ ಟ್ಯಾಪ್ ಮಾಡಿ.
Ready-made parts | तैयार हिस्से | ಸಿದ್ಧ ಭಾಗಗಳು
What will change | क्या बदलेगा | ಏನು ಬದಲಾಗುತ್ತದೆ
Your 1 entry stays exactly as it is. You can undo this change later. | आपकी 1 एंट्री जैसी है वैसी ही रहेगी। यह बदलाव बाद में वापस ले सकते हैं। | ನಿಮ್ಮ 1 ನಮೂದು ಹಾಗೆಯೇ ಇರುತ್ತದೆ. ಈ ಬದಲಾವಣೆಯನ್ನು ನಂತರ ರದ್ದುಗೊಳಿಸಬಹುದು.
Your {} entries stay exactly as they are. You can undo this change later. | आपकी {} एंट्री जैसी हैं वैसी ही रहेंगी। यह बदलाव बाद में वापस ले सकते हैं। | ನಿಮ್ಮ {} ನಮೂದುಗಳು ಹಾಗೆಯೇ ಇರುತ್ತವೆ. ಈ ಬದಲಾವಣೆಯನ್ನು ನಂತರ ರದ್ದುಗೊಳಿಸಬಹುದು.
This phone has no speech recogniser. Type the request instead. | इस फ़ोन में बोली पहचानने वाला नहीं है। लिखकर बताइए। | ಈ ಫೋನಿನಲ್ಲಿ ಮಾತು ಗುರುತಿಸುವಿಕೆ ಇಲ್ಲ. ಟೈಪ್ ಮಾಡಿ.
I didn't catch that. Tap the mic and speak again. | समझ नहीं आया। माइक दबाकर फिर से बोलें। | ಅರ್ಥವಾಗಲಿಲ್ಲ. ಮೈಕ್ ಒತ್ತಿ ಮತ್ತೆ ಮಾತನಾಡಿ.
The microphone is busy. Close other apps using it and try again. | माइक व्यस्त है। उसे इस्तेमाल कर रहे दूसरे ऐप बंद करके फिर कोशिश करें। | ಮೈಕ್ ಬ್ಯುಸಿ ಇದೆ. ಅದನ್ನು ಬಳಸುತ್ತಿರುವ ಬೇರೆ ಆ್ಯಪ್‌ಗಳನ್ನು ಮುಚ್ಚಿ ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.
Allow the microphone for Offgrid Studio. | Offgrid Studio के लिए माइक की अनुमति दें। | Offgrid Studio ಗೆ ಮೈಕ್ ಅನುಮತಿ ನೀಡಿ.
The offline speech pack for this language isn't on the phone yet. Download it once (button below), or type the request. | इस भाषा का ऑफ़लाइन बोली पैक अभी फ़ोन पर नहीं है। एक बार डाउनलोड करें (नीचे बटन), या लिखकर बताइए। | ಈ ಭಾಷೆಯ ಆಫ್‌ಲೈನ್ ಮಾತಿನ ಪ್ಯಾಕ್ ಇನ್ನೂ ಫೋನಿನಲ್ಲಿ ಇಲ್ಲ. ಒಮ್ಮೆ ಡೌನ್‌ಲೋಡ್ ಮಾಡಿ (ಕೆಳಗಿನ ಬಟನ್), ಅಥವಾ ಟೈಪ್ ಮಾಡಿ.
Speech is busy. Try again in a moment. | बोली पहचान व्यस्त है। थोड़ी देर में फिर कोशिश करें। | ಮಾತು ಗುರುತಿಸುವಿಕೆ ಬ್ಯುಸಿ ಇದೆ. ಸ್ವಲ್ಪ ಹೊತ್ತಿನ ನಂತರ ಪ್ರಯತ್ನಿಸಿ.
Speech stopped (code {}). Try again or type the request. | बोली पहचान रुक गई (कोड {})। फिर कोशिश करें या लिखकर बताइए। | ಮಾತು ಗುರುತಿಸುವಿಕೆ ನಿಂತಿತು (ಕೋಡ್ {}). ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ ಅಥವಾ ಟೈಪ್ ಮಾಡಿ.

# --- what the planner says
Offgrid Studio can't do {}: it works offline with ready-made parts (lists, forms, totals, dates, reminders, NFC tags, fingerprint lock, sound triggers). Nothing was changed. | Offgrid Studio में {} नहीं हो सकता: यह बिना इंटरनेट तैयार हिस्सों से काम करता है (सूची, फ़ॉर्म, कुल, तारीख, रिमाइंडर, NFC टैग, फ़िंगरप्रिंट लॉक, आवाज़ ट्रिगर)। कुछ नहीं बदला गया। | Offgrid Studio ಇಂದ {} ಸಾಧ್ಯವಿಲ್ಲ: ಇದು ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಸಿದ್ಧ ಭಾಗಗಳಿಂದ ಕೆಲಸ ಮಾಡುತ್ತದೆ (ಪಟ್ಟಿ, ಫಾರ್ಮ್, ಒಟ್ಟು, ದಿನಾಂಕ, ಜ್ಞಾಪನೆ, NFC ಟ್ಯಾಗ್, ಬೆರಳಚ್ಚು ಲಾಕ್, ಧ್ವನಿ ಟ್ರಿಗರ್). ಏನೂ ಬದಲಾಗಿಲ್ಲ.
taking payments | पेमेंट लेना | ಹಣ ಸ್ವೀಕರಿಸುವುದು
sending messages | मैसेज भेजना | ಸಂದೇಶ ಕಳುಹಿಸುವುದು
websites | वेबसाइट | ವೆಬ್‌ಸೈಟ್‌ಗಳು
games | गेम | ಆಟಗಳು
video | वीडियो | ವೀಡಿಯೊ
maps and location | नक्शे और लोकेशन | ನಕ್ಷೆ ಮತ್ತು ಸ್ಥಳ
chat | चैट | ಚಾಟ್
I didn't hear a request. Try: "Make me an app for my tailoring orders". | कोई अनुरोध सुनाई नहीं दिया। ऐसे बोलें: "सिलाई के ऑर्डर के लिए ऐप बनाओ"। | ಯಾವುದೇ ವಿನಂತಿ ಕೇಳಿಸಲಿಲ್ಲ. ಹೀಗೆ ಹೇಳಿ: "ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಆ್ಯಪ್ ಮಾಡಿ".
What should the app keep track of? Pick one below, or say it like: "an app for my flower shop orders". | ऐप किसका हिसाब रखे? नीचे से चुनें, या ऐसे बोलें: "फूलों की दुकान के ऑर्डर के लिए ऐप"। | ಆ್ಯಪ್ ಯಾವುದರ ಲೆಕ್ಕ ಇಡಬೇಕು? ಕೆಳಗೆ ಒಂದನ್ನು ಆರಿಸಿ, ಅಥವಾ ಹೀಗೆ ಹೇಳಿ: "ಹೂವಿನ ಅಂಗಡಿಯ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಆ್ಯಪ್".
Kind of app: {} (made from your words) | ऐप का प्रकार: {} (आपके शब्दों से) | ಆ್ಯಪ್ ಪ್ರಕಾರ: {} (ನಿಮ್ಮ ಮಾತುಗಳಿಂದ)
Kind of app: {} | ऐप का प्रकार: {} | ಆ್ಯಪ್ ಪ್ರಕಾರ: {}
Column asked for: {} | माँगा गया कॉलम: {} | ಕೇಳಿದ ಕಾಲಮ್: {}
Reminder {} day(s) before {} | {2} से {1} दिन पहले रिमाइंडर | {2}: {1} ದಿನ ಮುಂಚೆ ಜ್ಞಾಪನೆ
{} day(s) before {} | {2} से {1} दिन पहले | {2}: {1} ದಿನ ಮುಂಚೆ
Open entries with an NFC tag | NFC टैग से एंट्री खोलें | NFC ಟ್ಯಾಗ್‌ನಿಂದ ನಮೂದು ತೆರೆಯಿರಿ
Total of {} | {} का कुल | {} ಒಟ್ಟು
Left out: {} (needs the internet). You can still note it down here. | छोड़ा गया: {} (इंटरनेट चाहिए)। आप इसे यहाँ लिख सकते हैं। | ಬಿಟ್ಟದ್ದು: {} (ಇಂಟರ್ನೆಟ್ ಬೇಕು). ನೀವು ಅದನ್ನು ಇಲ್ಲಿ ಬರೆದಿಡಬಹುದು.
My Records | मेरा रिकॉर्ड | ನನ್ನ ದಾಖಲೆಗಳು
I didn't hear a change. Try: "Add a phone number column". | कोई बदलाव सुनाई नहीं दिया। ऐसे बोलें: "फ़ोन नंबर का कॉलम जोड़ो"। | ಯಾವುದೇ ಬದಲಾವಣೆ ಕೇಳಿಸಲಿಲ್ಲ. ಹೀಗೆ ಹೇಳಿ: "ಫೋನ್ ನಂಬರ್ ಕಾಲಮ್ ಸೇರಿಸಿ".
Reminders turned off | रिमाइंडर बंद किए | ಜ್ಞಾಪನೆಗಳನ್ನು ಆಫ್ ಮಾಡಲಾಗಿದೆ
This app has no date column for reminders yet. Say "add a due date column" first. | इस ऐप में रिमाइंडर के लिए तारीख का कॉलम नहीं है। पहले बोलें "डिलीवरी की तारीख का कॉलम जोड़ो"। | ಈ ಆ್ಯಪ್‌ನಲ್ಲಿ ಜ್ಞಾಪನೆಗೆ ದಿನಾಂಕದ ಕಾಲಮ್ ಇಲ್ಲ. ಮೊದಲು "ಕೊನೆಯ ದಿನಾಂಕ ಕಾಲಮ್ ಸೇರಿಸಿ" ಎಂದು ಹೇಳಿ.
NFC tags turned off | NFC टैग बंद | NFC ಟ್ಯಾಗ್ ಆಫ್
Open records with an NFC tag | NFC टैग से रिकॉर्ड खोलें | NFC ಟ್ಯಾಗ್‌ನಿಂದ ದಾಖಲೆ ತೆರೆಯಿರಿ
Fingerprint lock removed | फ़िंगरप्रिंट लॉक हटाया | ಬೆರಳಚ್ಚು ಲಾಕ್ ತೆಗೆಯಲಾಗಿದೆ
Fingerprint lock added | फ़िंगरप्रिंट लॉक लगाया | ಬೆರಳಚ್ಚು ಲಾಕ್ ಹಾಕಲಾಗಿದೆ
App renamed to {} | ऐप का नया नाम: {} | ಆ್ಯಪ್‌ನ ಹೊಸ ಹೆಸರು: {}
There is no "{}" column in {}. | {2} में "{1}" कॉलम नहीं है। | {2} ನಲ್ಲಿ "{1}" ಕಾಲಮ್ ಇಲ್ಲ.
Column {} renamed to {} | कॉलम {1} का नया नाम: {2} | ಕಾಲಮ್ {1} ನ ಹೊಸ ಹೆಸರು: {2}
I couldn't find which column to remove. The columns are: {}. | कौन सा कॉलम हटाना है, समझ नहीं आया। कॉलम ये हैं: {}। | ಯಾವ ಕಾಲಮ್ ತೆಗೆಯಬೇಕು ಎಂದು ತಿಳಿಯಲಿಲ್ಲ. ಕಾಲಮ್‌ಗಳು: {}.
An app needs at least one column. | ऐप में कम से कम एक कॉलम चाहिए। | ಆ್ಯಪ್‌ಗೆ ಕನಿಷ್ಠ ಒಂದು ಕಾಲಮ್ ಬೇಕು.
{} is the main column of {}, so it stays. | {1}, {2} का मुख्य कॉलम है, इसलिए यह रहेगा। | {1}, {2} ನ ಮುಖ್ಯ ಕಾಲಮ್, ಆದ್ದರಿಂದ ಇರುತ್ತದೆ.
Column {} hidden (its old entries are kept and come back if you undo) | कॉलम {} छिपाया (पुरानी एंट्री रखी हैं, वापस लेने पर लौट आएँगी) | ಕಾಲಮ್ {} ಮರೆಮಾಡಲಾಗಿದೆ (ಹಳೆಯ ನಮೂದುಗಳು ಉಳಿದಿವೆ, ರದ್ದುಗೊಳಿಸಿದರೆ ಮರಳುತ್ತವೆ)
{} already has a {} column. | {1} में पहले से {2} कॉलम है। | {1} ನಲ್ಲಿ ಈಗಾಗಲೇ {2} ಕಾಲಮ್ ಇದೆ.
New column: {} ({}) | नया कॉलम: {} ({}) | ಹೊಸ ಕಾಲಮ್: {} ({})
I couldn't match that to a change. You can say things like "add a phone number column", "remove the item column", "remind me 2 days before due" or "lock it with fingerprint". | यह कौन सा बदलाव है, समझ नहीं आया। आप ऐसे बोल सकते हैं: "फ़ोन नंबर का कॉलम जोड़ो", "आइटम का कॉलम हटाओ", "2 दिन पहले याद दिलाओ" या "फ़िंगरप्रिंट लॉक लगाओ"। | ಅದು ಯಾವ ಬದಲಾವಣೆ ಎಂದು ತಿಳಿಯಲಿಲ್ಲ. ಹೀಗೆ ಹೇಳಬಹುದು: "ಫೋನ್ ನಂಬರ್ ಕಾಲಮ್ ಸೇರಿಸಿ", "ವಸ್ತು ಕಾಲಮ್ ತೆಗೆದುಹಾಕಿ", "2 ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ" ಅಥವಾ "ಬೆರಳಚ್ಚು ಲಾಕ್ ಹಾಕಿ".
Udhar / credit | उधार | ಸಾಲ / ಉದ್ರಿ
Staff wages | स्टाफ़ की मज़दूरी | ಸಿಬ್ಬಂದಿ ಸಂಬಳ
Customers | ग्राहक | ಗ್ರಾಹಕರು
Stock | स्टॉक | ಸ್ಟಾಕ್
Fees | फ़ीस | ಶುಲ್ಕ
Milk | दूध | ಹಾಲು

"""

    /** Separate apps: the "Get app" button and each kind of app's line on its landing page. (TABLE2 is at the JVM's 64 KB limit for one string.) */
    private const val TABLE3 = """
Get app | ऐप पाएं | ಆ್ಯಪ್ ಪಡೆಯಿರಿ
Every student, every fee, on time. | हर छात्र, हर फ़ीस, समय पर। | ಪ್ರತಿ ವಿದ್ಯಾರ್ಥಿ, ಪ್ರತಿ ಶುಲ್ಕ, ಸಮಯಕ್ಕೆ ಸರಿಯಾಗಿ.
Every order, measured and delivered. | हर ऑर्डर, नापा और पहुँचाया। | ಪ್ರತಿ ಆರ್ಡರ್, ಅಳತೆ ಮಾಡಿ ತಲುಪಿಸಲಾಗಿದೆ.
Know where every rupee goes. | जानें हर रुपया कहाँ जाता है। | ಪ್ರತಿ ರೂಪಾಯಿ ಎಲ್ಲಿ ಹೋಗುತ್ತದೆ ಎಂದು ತಿಳಿಯಿರಿ.
Every litre counted, every day. | हर लीटर गिना, हर दिन। | ಪ್ರತಿ ಲೀಟರ್ ಲೆಕ್ಕ, ಪ್ರತಿದಿನ.
Who owes what, always clear. | किसका कितना बाकी, हमेशा साफ़। | ಯಾರು ಎಷ್ಟು ಬಾಕಿ, ಯಾವಾಗಲೂ ಸ್ಪಷ್ಟ.
Your stock, always in view. | आपका स्टॉक, हमेशा नज़र में। | ನಿಮ್ಮ ಸ್ಟಾಕ್, ಯಾವಾಗಲೂ ಕಣ್ಣ ಮುಂದೆ.
Your team, present and paid. | आपकी टीम, हाज़िर और भुगतान सहित। | ನಿಮ್ಮ ತಂಡ, ಹಾಜರಿ ಮತ್ತು ಸಂಬಳ ಸಮೇತ.
Care, on time, every time. | देखभाल, समय पर, हर बार। | ಆರೈಕೆ, ಸಮಯಕ್ಕೆ, ಪ್ರತಿ ಬಾರಿ.
Every rent, collected on time. | हर किराया, समय पर वसूला। | ಪ್ರತಿ ಬಾಡಿಗೆ, ಸಮಯಕ್ಕೆ ಸಂಗ್ರಹ.
Every booking, never missed. | हर बुकिंग, कभी न छूटे। | ಪ್ರತಿ ಬುಕಿಂಗ್, ಎಂದಿಗೂ ತಪ್ಪದು.
Every sale, written and summed. | हर बिक्री, लिखी और जोड़ी गई। | ಪ್ರತಿ ಮಾರಾಟ, ಬರೆದು ಲೆಕ್ಕ ಹಾಕಲಾಗಿದೆ.
Every order, from ask to done. | हर ऑर्डर, माँग से पूरा होने तक। | ಪ್ರತಿ ಆರ್ಡರ್, ಕೇಳಿದಂದಿನಿಂದ ಮುಗಿಯುವವರೆಗೆ.
Your register, ready on its own. | आपका रजिस्टर, अपने आप में तैयार। | ನಿಮ್ಮ ರಿಜಿಸ್ಟರ್, ತಾನೇ ಸಿದ್ಧ.
# --- worked-out columns and removing a copy
Worked out: | अपने आप निकला: | ತಾನೇ ಲೆಕ್ಕ:
Worked out by itself: {} | अपने आप निकलेगा: {} | ತಾನೇ ಲೆಕ್ಕವಾಗುತ್ತದೆ: {}
New column: {}, worked out by itself ({}) | नया कॉलम: {}, अपने आप निकलेगा ({}) | ಹೊಸ ಕಾಲಮ್: {}, ತಾನೇ ಲೆಕ್ಕವಾಗುತ್ತದೆ ({})
It is also on the phone as its own app. You'll be asked to remove that too. | यह फ़ोन पर अलग ऐप के रूप में भी है। उसे हटाने के लिए भी पूछा जाएगा। | ಇದು ಫೋನಿನಲ್ಲಿ ಪ್ರತ್ಯೇಕ ಆ್ಯಪ್ ಆಗಿಯೂ ಇದೆ. ಅದನ್ನೂ ತೆಗೆಯಲು ಕೇಳಲಾಗುತ್ತದೆ.
Stock & Profit | स्टॉक और मुनाफ़ा | ಸ್ಟಾಕ್ ಮತ್ತು ಲಾಭ
Remove from phone | फ़ोन से हटाएँ | ಫೋನಿನಿಂದ ತೆಗೆಯಿರಿ
Keep them | रहने दें | ಇರಲಿ
That is something to do, not something to keep track of. Offgrid Studio makes apps that keep records. Say what you write down, like: "an app for my bakery orders". | यह कोई काम करने को कहा है, हिसाब रखने को नहीं। Offgrid Studio हिसाब रखने वाले ऐप बनाता है। बताइए आप क्या लिखकर रखते हैं, जैसे: "मेरी बेकरी के ऑर्डर का ऐप"। | ಇದು ಮಾಡಬೇಕಾದ ಕೆಲಸ, ಲೆಕ್ಕ ಇಡುವುದಲ್ಲ. Offgrid Studio ದಾಖಲೆ ಇಡುವ ಆ್ಯಪ್‌ಗಳನ್ನು ಮಾಡುತ್ತದೆ. ನೀವು ಏನು ಬರೆದಿಡುತ್ತೀರಿ ಎಂದು ಹೇಳಿ, ಉದಾ: "ನನ್ನ ಬೇಕರಿ ಆರ್ಡರ್‌ಗಳಿಗೆ ಆ್ಯಪ್".
Sold | बिका | ಮಾರಾಟವಾದದ್ದು
Remaining | बचा हुआ | ಉಳಿದದ್ದು
Cost price | खरीद मूल्य | ಖರೀದಿ ಬೆಲೆ
Selling price | बिक्री मूल्य | ಮಾರಾಟ ಬೆಲೆ
Profit / Loss | मुनाफ़ा / घाटा | ಲಾಭ / ನಷ್ಟ
Profit % | मुनाफ़ा % | ಲಾಭ %
Profit | मुनाफ़ा | ಲಾಭ
Pending | बाकी | ಬಾಕಿ
"""

    private const val TABLE2 = """
# --- kinds of apps
Tailor Orders | सिलाई के ऑर्डर | ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳು
Milk Deliveries | दूध का हिसाब | ಹಾಲಿನ ಲೆಕ್ಕ
Tuition Fees | ट्यूशन फ़ीस | ಟ್ಯೂಷನ್ ಶುಲ್ಕ
Repair Jobs | मरम्मत के काम | ರಿಪೇರಿ ಕೆಲಸಗಳು
Service Jobs | सर्विस के काम | ಸೇವಾ ಕೆಲಸಗಳು
Credit Book | उधार खाता | ಸಾಲದ ಪುಸ್ತಕ
Rent Book | किराया खाता | ಬಾಡಿಗೆ ಪುಸ್ತಕ
Stock List | स्टॉक सूची | ಸ್ಟಾಕ್ ಪಟ್ಟಿ
Expenses | खर्च | ಖರ್ಚುಗಳು
Bills | बिल | ಬಿಲ್‌ಗಳು
Appointments | अपॉइंटमेंट | ಅಪಾಯಿಂಟ್‌ಮೆಂಟ್‌ಗಳು
Patients | मरीज़ | ರೋಗಿಗಳು
Medicines | दवाइयाँ | ಔಷಧಗಳು
Members | सदस्य | ಸದಸ್ಯರು
Attendance | हाज़िरी | ಹಾಜರಾತಿ
Staff Wages | स्टाफ़ की मज़दूरी | ಸಿಬ್ಬಂದಿ ಸಂಬಳ
Event Bookings | इवेंट बुकिंग | ಕಾರ್ಯಕ್ರಮ ಬುಕಿಂಗ್
Photo Shoots | फ़ोटो शूट | ಫೋಟೋ ಶೂಟ್‌ಗಳು
Cake Orders | केक के ऑर्डर | ಕೇಕ್ ಆರ್ಡರ್‌ಗಳು
Laundry | धुलाई | ಲಾಂಡ್ರಿ
Tiffin Service | टिफ़िन सेवा | ಟಿಫಿನ್ ಸೇವೆ
Daily Sales | रोज़ की बिक्री | ದಿನದ ಮಾರಾಟ
Farm Book | खेती खाता | ಕೃಷಿ ಪುಸ್ತಕ
Trips | सफ़र | ಪ್ರಯಾಣಗಳು
Library | लाइब्रेरी | ಗ್ರಂಥಾಲಯ
Donations | दान | ದೇಣಿಗೆಗಳು
Savings Group | बचत समूह | ಉಳಿತಾಯ ಗುಂಪು
Tasks | काम | ಕೆಲಸಗಳು
Contacts | संपर्क | ಸಂಪರ್ಕಗಳು
Visitors | आगंतुक | ಸಂದರ್ಶಕರು
Site Materials | साइट का सामान | ಸೈಟ್ ಸಾಮಗ್ರಿ
Recharges | रिचार्ज | ರೀಚಾರ್ಜ್‌ಗಳು
Livestock | पशुधन | ಜಾನುವಾರು
Purchases | खरीद | ಖರೀದಿಗಳು
Sales | बिक्री | ಮಾರಾಟ
Payments | भुगतान | ಪಾವತಿಗಳು
Accounts | हिसाब | ಲೆಕ್ಕ
Orders | ऑर्डर | ಆರ್ಡರ್‌ಗಳು
Order Book | ऑर्डर बुक | ಆರ್ಡರ್ ಪುಸ್ತಕ
My Register | मेरा रजिस्टर | ನನ್ನ ರಿಜಿಸ್ಟರ್

# --- columns and their kinds
Name | नाम | ಹೆಸರು
Item | आइटम | ವಸ್ತು
Balance | बाकी | ಬಾಕಿ
Due | देय तारीख | ಕೊನೆಯ ದಿನ
Quantity | मात्रा | ಪ್ರಮಾಣ
Amount | रकम | ಮೊತ್ತ
Date | तारीख | ದಿನಾಂಕ
Paid | चुकाया | ಪಾವತಿಯಾಗಿದೆ
Class | कक्षा | ತರಗತಿ
Fee | फ़ीस | ಶುಲ್ಕ
Device | डिवाइस | ಸಾಧನ
Problem | समस्या | ಸಮಸ್ಯೆ
Charge | चार्ज | ಶುಲ್ಕ
Work | काम | ಕೆಲಸ
Phone | फ़ोन | ಫೋನ್
Address | पता | ವಿಳಾಸ
Room | कमरा | ಕೊಠಡಿ
Rent | किराया | ಬಾಡಿಗೆ
Price | दाम | ಬೆಲೆ
Spent on | किस पर खर्च | ಯಾವುದಕ್ಕೆ ಖರ್ಚು
Notes | नोट | ಟಿಪ್ಪಣಿ
Bill | बिल | ಬಿಲ್
Service | सेवा | ಸೇವೆ
Next visit | अगली बार आना | ಮುಂದಿನ ಭೇಟಿ
Medicine | दवा | ಔಷಧ
Expiry | एक्सपायरी | ಅವಧಿ ಮುಕ್ತಾಯ
Present | हाज़िर | ಹಾಜರ್
Wage | मज़दूरी | ಕೂಲಿ
Event date | इवेंट की तारीख | ಕಾರ್ಯಕ್ರಮದ ದಿನಾಂಕ
Guests | मेहमान | ಅತಿಥಿಗಳು
Advance | एडवांस | ಮುಂಗಡ
Shoot date | शूट की तारीख | ಶೂಟ್ ದಿನಾಂಕ
Clothes | कपड़े | ಬಟ್ಟೆಗಳು
Ready by | कब तक तैयार | ಸಿದ್ಧವಾಗುವ ದಿನ
Done | हो गया | ಮುಗಿದಿದೆ
Meals | खाना | ಊಟಗಳು
Crop | फ़सल | ಬೆಳೆ
Trip | सफ़र | ಪ್ರಯಾಣ
Kilometres | किलोमीटर | ಕಿಲೋಮೀಟರ್
Book | किताब | ಪುಸ್ತಕ
Return by | लौटाने की तारीख | ಹಿಂತಿರುಗಿಸುವ ದಿನ
Returned | लौटा दी | ಹಿಂತಿರುಗಿಸಲಾಗಿದೆ
Task | काम | ಕೆಲಸ
Purpose | मकसद | ಉದ್ದೇಶ
Material | सामान | ಸಾಮಗ್ರಿ
Supplier | सप्लायर | ಸರಬರಾಜುದಾರ
Animal | पशु | ಪ್ರಾಣಿ
Measurements | नाप | ಅಳತೆ
Details | विवरण | ವಿವರಗಳು
Place | जगह | ಸ್ಥಳ
Paid by | किसने दिया | ಯಾರು ಪಾವತಿಸಿದರು
Paid on | भुगतान की तारीख | ಪಾವತಿ ದಿನಾಂಕ
Payment mode | भुगतान का तरीका | ಪಾವತಿ ವಿಧಾನ
Late fine | देरी का जुर्माना | ತಡವಾದ ದಂಡ
Discount | छूट | ರಿಯಾಯಿತಿ
Receipt no | रसीद नंबर | ರಸೀದಿ ಸಂಖ್ಯೆ
Email | ईमेल | ಇಮೇಲ್
Section | सेक्शन | ವಿಭಾಗ
Roll no | रोल नंबर | ರೋಲ್ ಸಂಖ್ಯೆ
Parent name | माता-पिता का नाम | ಪೋಷಕರ ಹೆಸರು
Guardian name | अभिभावक का नाम | ಪಾಲಕರ ಹೆಸರು
Guardian phone | अभिभावक का फ़ोन | ಪಾಲಕರ ಫೋನ್
Mother phone | माँ का फ़ोन | ತಾಯಿಯ ಫೋನ್
Father phone | पिता का फ़ोन | ತಂದೆಯ ಫೋನ್
Month | महीना | ತಿಂಗಳು
{} already shows the total of {} at the top of its list. | {1} की सूची के ऊपर {2} का कुल पहले से दिखता है। | {1} ಪಟ್ಟಿಯ ಮೇಲೆ {2} ಒಟ್ಟು ಈಗಾಗಲೇ ಕಾಣುತ್ತದೆ.
Parent phone | माता-पिता का फ़ोन | ಪೋಷಕರ ಫೋನ್
Customer | ग्राहक | ಗ್ರಾಹಕ
Text | टेक्स्ट | ಪಠ್ಯ
Amount (₹) | रकम (₹) | ಮೊತ್ತ (₹)
Number | संख्या | ಸಂಖ್ಯೆ
Yes / No | हाँ / नहीं | ಹೌದು / ಇಲ್ಲ
yes | हाँ | ಹೌದು
rupees | रुपये | ರೂಪಾಯಿ
no | नहीं | ಇಲ್ಲ

# --- an app's page
Unlock {} | {} खोलें | {} ಅನ್‌ಲಾಕ್ ಮಾಡಿ
Only the owner can open this app | यह ऐप सिर्फ़ मालिक खोल सकता है | ಈ ಆ್ಯಪ್ ಅನ್ನು ಮಾಲೀಕರು ಮಾತ್ರ ತೆರೆಯಬಹುದು
Tap the fingerprint to try again | फिर कोशिश के लिए फ़िंगरप्रिंट पर टैप करें | ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಲು ಬೆರಳಚ್ಚಿನ ಮೇಲೆ ಟ್ಯಾಪ್ ಮಾಡಿ
Unlock | खोलें | ಅನ್‌ಲಾಕ್
Locked to the owner's fingerprint | मालिक के फ़िंगरप्रिंट से लॉक | ಮಾಲೀಕರ ಬೆರಳಚ್ಚಿನಿಂದ ಲಾಕ್ ಆಗಿದೆ
Change by voice | आवाज़ से बदलें | ಧ್ವನಿಯಿಂದ ಬದಲಿಸಿ
Test report & plan | टेस्ट रिपोर्ट और प्लान | ಪರೀಕ್ಷಾ ವರದಿ ಮತ್ತು ಯೋಜನೆ
Teach a sound | आवाज़ सिखाएँ | ಧ್ವನಿ ಕಲಿಸಿ
Undo last change | पिछला बदलाव वापस लें | ಕೊನೆಯ ಬದಲಾವಣೆ ರದ್ದುಮಾಡಿ
Back to the earlier version. Entries kept. | पिछले संस्करण पर लौटे। एंट्री रखी गईं। | ಹಿಂದಿನ ಆವೃತ್ತಿಗೆ ಮರಳಿದೆ. ನಮೂದುಗಳು ಉಳಿದಿವೆ.
Delete app | ऐप हटाएँ | ಆ್ಯಪ್ ಅಳಿಸಿ
Reminders on | रिमाइंडर चालू | ಜ್ಞಾಪನೆ ಆನ್
Listen for {} | {} को सुनें | {} ಆಲಿಸಿ
While this app is open | जब तक यह ऐप खुला है | ಈ ಆ್ಯಪ್ ತೆರೆದಿರುವಾಗ
Search {} | {} में खोजें | {} ನಲ್ಲಿ ಹುಡುಕಿ
No entries yet | अभी कोई एंट्री नहीं | ಇನ್ನೂ ನಮೂದುಗಳಿಲ್ಲ
Tap “Add” to write the first one. | पहली एंट्री लिखने के लिए “जोड़ें” दबाएँ। | ಮೊದಲನೆಯದನ್ನು ಬರೆಯಲು “ಸೇರಿಸಿ” ಒತ್ತಿ.
Deleted {} | {} हटाया | {} ಅಳಿಸಲಾಗಿದೆ
Total {} | कुल {} | ಒಟ್ಟು {}
Same as the total written in the register | रजिस्टर में लिखे कुल के बराबर | ರಿಜಿಸ್ಟರ್‌ನಲ್ಲಿ ಬರೆದ ಒಟ್ಟಿಗೆ ಸಮ
Register page said {} | रजिस्टर के पन्ने पर {} लिखा था | ರಿಜಿಸ್ಟರ್ ಪುಟದಲ್ಲಿ {} ಇತ್ತು
Untitled | बिना नाम | ಹೆಸರಿಲ್ಲ
Has NFC tag | NFC टैग है | NFC ಟ್ಯಾಗ್ ಇದೆ
Delete this entry? | यह एंट्री हटाएँ? | ಈ ನಮೂದನ್ನು ಅಳಿಸಬೇಕೆ?
The microphone is needed to listen for {}. | {} सुनने के लिए माइक चाहिए। | {} ಆಲಿಸಲು ಮೈಕ್ ಬೇಕು.
Heard {} | {} सुनाई दिया | {} ಕೇಳಿಸಿತು
Heard: {} | सुनाई दिया: {} | ಕೇಳಿಸಿತು: {}

# --- an entry
New entry | नई एंट्री | ಹೊಸ ನಮೂದು
Entry | एंट्री | ನಮೂದು
The phone's voice isn't ready yet. Try again in a moment. | फ़ोन की आवाज़ अभी तैयार नहीं है। थोड़ी देर में फिर कोशिश करें। | ಫೋನಿನ ಧ್ವನಿ ಇನ್ನೂ ಸಿದ್ಧವಿಲ್ಲ. ಸ್ವಲ್ಪ ಹೊತ್ತಿನ ನಂತರ ಪ್ರಯತ್ನಿಸಿ.
Read aloud | पढ़कर सुनाएँ | ಓದಿ ಹೇಳಿ
18-12 or 18 Dec | 18-12 या 18 Dec | 18-12 ಅಥವಾ 18 Dec
Pick a date | तारीख चुनें | ದಿನಾಂಕ ಆರಿಸಿ
NFC tag linked | NFC टैग जुड़ा है | NFC ಟ್ಯಾಗ್ ಜೋಡಿಸಲಾಗಿದೆ
No NFC tag yet | अभी कोई NFC टैग नहीं | ಇನ್ನೂ NFC ಟ್ಯಾಗ್ ಇಲ್ಲ
Tag ••{} opens this entry from anywhere in the app | टैग ••{} से यह एंट्री ऐप में कहीं से भी खुलती है | ಟ್ಯಾಗ್ ••{} ಈ ನಮೂದನ್ನು ಆ್ಯಪ್‌ನ ಎಲ್ಲಿಂದಲಾದರೂ ತೆರೆಯುತ್ತದೆ
Stick a tag on the customer's bag; tapping it opens this entry | ग्राहक के थैले पर टैग चिपकाएँ; उसे छूते ही यह एंट्री खुलेगी | ಗ್ರಾಹಕರ ಚೀಲಕ್ಕೆ ಟ್ಯಾಗ್ ಅಂಟಿಸಿ; ಅದನ್ನು ತಾಗಿಸಿದರೆ ಈ ನಮೂದು ತೆರೆಯುತ್ತದೆ
This phone has no NFC. | इस फ़ोन में NFC नहीं है। | ಈ ಫೋನಿನಲ್ಲಿ NFC ಇಲ್ಲ.
Turn on NFC in the phone's Settings first. | पहले फ़ोन की सेटिंग्स में NFC चालू करें। | ಮೊದಲು ಫೋನಿನ ಸೆಟ್ಟಿಂಗ್ಸ್‌ನಲ್ಲಿ NFC ಆನ್ ಮಾಡಿ.
Save entry | एंट्री सेव करें | ನಮೂದು ಉಳಿಸಿ
Save changes | बदलाव सेव करें | ಬದಲಾವಣೆ ಉಳಿಸಿ
Hold a tag to the back of the phone | टैग को फ़ोन के पीछे लगाएँ | ಟ್ಯಾಗ್ ಅನ್ನು ಫೋನಿನ ಹಿಂಭಾಗಕ್ಕೆ ಹಿಡಿಯಿರಿ
Near the camera on most phones | ज़्यादातर फ़ोन में कैमरे के पास | ಹೆಚ್ಚಿನ ಫೋನ್‌ಗಳಲ್ಲಿ ಕ್ಯಾಮೆರಾ ಹತ್ತಿರ
It will be removed from {}. | यह {} से हट जाएगी। | ಇದನ್ನು {} ನಿಂದ ತೆಗೆದುಹಾಕಲಾಗುತ್ತದೆ.
Entry deleted | एंट्री हटाई | ನಮೂದು ಅಳಿಸಲಾಗಿದೆ
Tag linked to {} | टैग {} से जुड़ा | ಟ್ಯಾಗ್ {} ಗೆ ಜೋಡಿಸಲಾಗಿದೆ
This tag isn't linked yet. Open an entry and tap "Link NFC tag". | यह टैग अभी किसी एंट्री से नहीं जुड़ा। कोई एंट्री खोलकर टैग जोड़ें। | ಈ ಟ್ಯಾಗ್ ಇನ್ನೂ ಜೋಡಿಸಿಲ್ಲ. ಒಂದು ನಮೂದು ತೆರೆದು ಟ್ಯಾಗ್ ಜೋಡಿಸಿ.

# --- teach a sound
Counter bell | काउंटर की घंटी | ಕೌಂಟರ್ ಗಂಟೆ
Customer at the counter | काउंटर पर ग्राहक | ಕೌಂಟರ್‌ನಲ್ಲಿ ಗ್ರಾಹಕರು
Play the sound once after tapping Record. | रिकॉर्ड दबाने के बाद आवाज़ एक बार चलाएँ। | ರೆಕಾರ್ಡ್ ಒತ್ತಿದ ನಂತರ ಧ್ವನಿಯನ್ನು ಒಮ್ಮೆ ಪ್ಲೇ ಮಾಡಿ.
Listening… play the sound now | सुन रहा है… अब आवाज़ चलाएँ | ಕೇಳುತ್ತಿದೆ… ಈಗ ಧ್ವನಿ ಪ್ಲೇ ಮಾಡಿ
The microphone is busy. Close other apps that use it. | माइक व्यस्त है। उसे इस्तेमाल करने वाले दूसरे ऐप बंद करें। | ಮೈಕ್ ಬ್ಯುಸಿ ಇದೆ. ಅದನ್ನು ಬಳಸುವ ಬೇರೆ ಆ್ಯಪ್‌ಗಳನ್ನು ಮುಚ್ಚಿ.
I couldn't hear it clearly over the room. Play it closer to the phone. | कमरे के शोर में साफ़ नहीं सुना। फ़ोन के पास चलाएँ। | ಕೋಣೆಯ ಶಬ್ದದಲ್ಲಿ ಸ್ಪಷ್ಟವಾಗಿ ಕೇಳಿಸಲಿಲ್ಲ. ಫೋನಿನ ಹತ್ತಿರ ಪ್ಲೇ ಮಾಡಿ.
Example {} sounded different from the others, so I dropped it. Record it again. | उदाहरण {} बाकियों से अलग लगा, इसलिए हटा दिया। फिर से रिकॉर्ड करें। | ಉದಾಹರಣೆ {} ಉಳಿದವುಗಳಿಗಿಂತ ಬೇರೆಯಾಗಿ ಕೇಳಿಸಿತು, ಹಾಗಾಗಿ ತೆಗೆದುಹಾಕಿದೆ. ಮತ್ತೆ ರೆಕಾರ್ಡ್ ಮಾಡಿ.
Got it. {} more to go. | मिल गया। {} और बाकी। | ಸಿಕ್ಕಿತು. ಇನ್ನೂ {} ಬಾಕಿ.
Learned. Play it once more to test. | सीख लिया। जाँचने के लिए एक बार और चलाएँ। | ಕಲಿತಿದೆ. ಪರೀಕ್ಷಿಸಲು ಇನ್ನೊಮ್ಮೆ ಪ್ಲೇ ಮಾಡಿ.
Play the sound once more… | आवाज़ एक बार और चलाएँ… | ಧ್ವನಿಯನ್ನು ಇನ್ನೊಮ್ಮೆ ಪ್ಲೇ ಮಾಡಿ…
I heard nothing clear. Try closer to the phone. | कुछ साफ़ नहीं सुना। फ़ोन के पास कोशिश करें। | ಏನೂ ಸ್ಪಷ್ಟವಾಗಿ ಕೇಳಿಸಲಿಲ್ಲ. ಫೋನಿನ ಹತ್ತಿರ ಪ್ರಯತ್ನಿಸಿ.
The microphone is busy. | माइक व्यस्त है। | ಮೈಕ್ ಬ್ಯುಸಿ ಇದೆ.
Sound | आवाज़ | ಧ್ವನಿ
That doesn't sound like {}. | यह {} जैसा नहीं लगता। | ಇದು {} ರೀತಿ ಕೇಳಿಸುತ್ತಿಲ್ಲ.
the sound you taught | सिखाई गई आवाज़ | ಕಲಿಸಿದ ಧ್ವನಿ
taught sounds | सिखाई गई आवाज़ें | ಕಲಿಸಿದ ಧ್ವನಿಗಳು
{} learned. Switch on listening in {}. | {1} सीख ली। {2} में सुनना चालू करें। | {1} ಕಲಿತಿದೆ. {2} ನಲ್ಲಿ ಆಲಿಸುವಿಕೆ ಆನ್ ಮಾಡಿ.
Play it about five times.\nThe phone learns it. | इसे लगभग पाँच बार चलाएँ।\nफ़ोन इसे सीख लेगा। | ಇದನ್ನು ಸುಮಾರು ಐದು ಬಾರಿ ಪ್ಲೇ ಮಾಡಿ.\nಫೋನ್ ಅದನ್ನು ಕಲಿಯುತ್ತದೆ.
Each recording becomes a short sound fingerprint on this phone. The audio itself isn't kept. | हर रिकॉर्डिंग इस फ़ोन पर एक छोटी आवाज़-पहचान बनती है। असली आवाज़ नहीं रखी जाती। | ಪ್ರತಿ ರೆಕಾರ್ಡಿಂಗ್ ಈ ಫೋನಿನಲ್ಲಿ ಚಿಕ್ಕ ಧ್ವನಿ ಗುರುತಾಗುತ್ತದೆ. ಆಡಿಯೊವನ್ನು ಇಡುವುದಿಲ್ಲ.
When heard, say | सुनने पर यह दिखाएँ | ಕೇಳಿದಾಗ ಇದನ್ನು ತೋರಿಸಿ
It matched: {}% | मेल खाया: {}% | ಹೊಂದಿಕೆಯಾಯಿತು: {}%
Not a match: {}% | मेल नहीं: {}% | ಹೊಂದಿಕೆಯಾಗಲಿಲ್ಲ: {}%
Record example {} of {} | उदाहरण {} / {} रिकॉर्ड करें | ಉದಾಹರಣೆ {} / {} ರೆಕಾರ್ಡ್ ಮಾಡಿ
Listening… | सुन रहा है… | ಕೇಳುತ್ತಿದೆ…
Test it | जाँचें | ಪರೀಕ್ಷಿಸಿ
Save sound | आवाज़ सेव करें | ಧ್ವನಿ ಉಳಿಸಿ

# --- checking a scanned page
{} page, {} rows, {} columns | {} पन्ना, {} पंक्तियाँ, {} कॉलम | {} ಪುಟ, {} ಸಾಲುಗಳು, {} ಕಾಲಮ್‌ಗಳು
{} pages, {} rows, {} columns | {} पन्ने, {} पंक्तियाँ, {} कॉलम | {} ಪುಟಗಳು, {} ಸಾಲುಗಳು, {} ಕಾಲಮ್‌ಗಳು
Read {} | {} पढ़ा | {} ಓದಲಾಗಿದೆ
Check what was read | जो पढ़ा गया उसे जाँचें | ಓದಿದ್ದನ್ನು ಪರಿಶೀಲಿಸಿ
Matches the written total | लिखे हुए कुल से मेल खाता है | ಬರೆದ ಒಟ್ಟಿಗೆ ಹೊಂದುತ್ತದೆ
Doesn't match the written total | लिखे हुए कुल से मेल नहीं खाता | ಬರೆದ ಒಟ್ಟಿಗೆ ಹೊಂದುವುದಿಲ್ಲ
No written total found | लिखा हुआ कुल नहीं मिला | ಬರೆದ ಒಟ್ಟು ಸಿಗಲಿಲ್ಲ
The page says {} and the entries add up to {}. | पन्ने पर {} लिखा है और एंट्री का जोड़ {} है। | ಪುಟದಲ್ಲಿ {} ಇದೆ, ನಮೂದುಗಳ ಒಟ್ಟು {}.
The page says {}, but the entries add up to {}. Check the highlighted amounts. | पन्ने पर {} लिखा है, पर एंट्री का जोड़ {} है। रंगी हुई रकम जाँचें। | ಪುಟದಲ್ಲಿ {} ಇದೆ, ಆದರೆ ನಮೂದುಗಳ ಒಟ್ಟು {}. ಗುರುತಿಸಿದ ಮೊತ್ತಗಳನ್ನು ಪರಿಶೀಲಿಸಿ.
The entries add up to {}. Tap to type the total written on the page. | एंट्री का जोड़ {} है। पन्ने पर लिखा कुल टाइप करने के लिए टैप करें। | ನಮೂದುಗಳ ಒಟ್ಟು {}. ಪುಟದಲ್ಲಿ ಬರೆದ ಒಟ್ಟು ಟೈಪ್ ಮಾಡಲು ಟ್ಯಾಪ್ ಮಾಡಿ.
Tap to type the total written on the page. | पन्ने पर लिखा कुल टाइप करने के लिए टैप करें। | ಪುಟದಲ್ಲಿ ಬರೆದ ಒಟ್ಟು ಟೈಪ್ ಮಾಡಲು ಟ್ಯಾಪ್ ಮಾಡಿ.
{} cell was hard to read — tap to check. Nothing is saved until you build. | {} खाना पढ़ने में मुश्किल था — जाँचने के लिए टैप करें। बनाने तक कुछ सेव नहीं होता। | {} ಕೋಶ ಓದಲು ಕಷ್ಟವಾಗಿತ್ತು — ಪರಿಶೀಲಿಸಲು ಟ್ಯಾಪ್ ಮಾಡಿ. ಆ್ಯಪ್ ಮಾಡುವವರೆಗೆ ಏನೂ ಉಳಿಸುವುದಿಲ್ಲ.
{} cells were hard to read — tap to check. Nothing is saved until you build. | {} खाने पढ़ने में मुश्किल थे — जाँचने के लिए टैप करें। बनाने तक कुछ सेव नहीं होता। | {} ಕೋಶಗಳು ಓದಲು ಕಷ್ಟವಾಗಿದ್ದವು — ಪರಿಶೀಲಿಸಲು ಟ್ಯಾಪ್ ಮಾಡಿ. ಆ್ಯಪ್ ಮಾಡುವವರೆಗೆ ಏನೂ ಉಳಿಸುವುದಿಲ್ಲ.
Tap a cell to correct it, a column name to rename it, or hold a row to remove it. | सुधारने के लिए खाने पर, नाम बदलने के लिए कॉलम के नाम पर टैप करें, या हटाने के लिए पंक्ति को दबाकर रखें। | ಸರಿಪಡಿಸಲು ಕೋಶವನ್ನು, ಹೆಸರು ಬದಲಿಸಲು ಕಾಲಮ್ ಹೆಸರನ್ನು ಟ್ಯಾಪ್ ಮಾಡಿ, ಅಥವಾ ತೆಗೆಯಲು ಸಾಲನ್ನು ಒತ್ತಿ ಹಿಡಿಯಿರಿ.
Your app | आपका ऐप | ನಿಮ್ಮ ಆ್ಯಪ್
App name | ऐप का नाम | ಆ್ಯಪ್ ಹೆಸರು
Remind me a day before | एक दिन पहले याद दिलाएँ | ಒಂದು ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ
Uses the {} column | {} कॉलम से | {} ಕಾಲಮ್ ಬಳಸುತ್ತದೆ
Next page | अगला पन्ना | ಮುಂದಿನ ಪುಟ
Build app | ऐप बनाएँ | ಆ್ಯಪ್ ಮಾಡಿ
Write the amount in numbers | रकम अंकों में लिखें | ಮೊತ್ತವನ್ನು ಅಂಕಿಗಳಲ್ಲಿ ಬರೆಯಿರಿ
{} is needed | {} ज़रूरी है | {} ಬೇಕು
Write {} in numbers, like 450 | {} अंकों में लिखें, जैसे 450 | {} ಅಂಕಿಗಳಲ್ಲಿ ಬರೆಯಿರಿ, ಉದಾ. 450
Write {} as a number | {} संख्या में लिखें | {} ಸಂಖ್ಯೆಯಲ್ಲಿ ಬರೆಯಿರಿ
Write a date like 18-12 or 18 Dec | तारीख ऐसे लिखें: 18-12 या 18 Dec | ದಿನಾಂಕವನ್ನು 18-12 ಅಥವಾ 18 Dec ರೀತಿ ಬರೆಯಿರಿ
A mobile number has 10 digits | मोबाइल नंबर में 10 अंक होते हैं | ಮೊಬೈಲ್ ಸಂಖ್ಯೆಯಲ್ಲಿ 10 ಅಂಕಿಗಳಿರುತ್ತವೆ
Keep {} under 120 letters | {} 120 अक्षरों से कम रखें | {} ಅನ್ನು 120 ಅಕ್ಷರಗಳೊಳಗೆ ಇಡಿ
Write a date like 18-12 | तारीख ऐसे लिखें: 18-12 | ದಿನಾಂಕವನ್ನು 18-12 ರೀತಿ ಬರೆಯಿರಿ
10 digit mobile number | 10 अंकों का मोबाइल नंबर | 10 ಅಂಕಿಯ ಮೊಬೈಲ್ ನಂಬರ್
{}, row {} | {}, पंक्ति {} | {}, ಸಾಲು {}
Column {} | कॉलम {} | ಕಾಲಮ್ {}
Column | कॉलम | ಕಾಲಮ್
Holds | इसमें | ಇದರಲ್ಲಿ
Remove row {}? | पंक्ति {} हटाएँ? | ಸಾಲು {} ತೆಗೆಯಬೇಕೆ?
Empty row | खाली पंक्ति | ಖಾಲಿ ಸಾಲು
Total written on the page | पन्ने पर लिखा कुल | ಪುಟದಲ್ಲಿ ಬರೆದ ಒಟ್ಟು
Build with the difference? | फ़र्क के साथ बनाएँ? | ವ್ಯತ್ಯಾಸದೊಂದಿಗೆ ಮಾಡಬೇಕೆ?
The entries add up to {} but the page says {}. The app's tester will record this difference in its report. | एंट्री का जोड़ {} है पर पन्ने पर {} लिखा है। ऐप का टेस्टर यह फ़र्क रिपोर्ट में दर्ज करेगा। | ನಮೂದುಗಳ ಒಟ್ಟು {} ಆದರೆ ಪುಟದಲ್ಲಿ {} ಇದೆ. ಆ್ಯಪ್‌ನ ಪರೀಕ್ಷಕ ಈ ವ್ಯತ್ಯಾಸವನ್ನು ವರದಿಯಲ್ಲಿ ದಾಖಲಿಸುತ್ತದೆ.
Build anyway | फिर भी बनाएँ | ಆದರೂ ಮಾಡಿ
Check again | फिर से जाँचें | ಮತ್ತೆ ಪರಿಶೀಲಿಸಿ
Hard to read | पढ़ने में मुश्किल | ಓದಲು ಕಷ್ಟ
Not a clear number | साफ़ अंक नहीं | ಸ್ಪಷ್ಟ ಅಂಕಿ ಅಲ್ಲ
Read "{}" as {} Check it | "{}" को {} पढ़ा। जाँच लें | "{}" ಅನ್ನು {} ಎಂದು ಓದಿದೆ. ಪರಿಶೀಲಿಸಿ
Read "{}" as {} | "{}" को {} पढ़ा | "{}" ಅನ್ನು {} ಎಂದು ಓದಿದೆ

# --- scanning
Fit the page inside the frame | पन्ने को फ़्रेम के अंदर रखें | ಪುಟವನ್ನು ಚೌಕಟ್ಟಿನೊಳಗೆ ಇರಿಸಿ
No writing found. Move closer and keep the page flat. | कुछ लिखा नहीं मिला। पास आएँ और पन्ना सीधा रखें। | ಯಾವುದೇ ಬರಹ ಸಿಗಲಿಲ್ಲ. ಹತ್ತಿರ ಬನ್ನಿ, ಪುಟವನ್ನು ಸಮತಟ್ಟಾಗಿ ಇಡಿ.
I found writing but no table. Fit the whole page, with its column names, in the frame. | लिखावट मिली पर तालिका नहीं। पूरा पन्ना, कॉलम के नामों के साथ, फ़्रेम में रखें। | ಬರಹ ಸಿಕ್ಕಿತು ಆದರೆ ಕೋಷ್ಟಕ ಇಲ್ಲ. ಕಾಲಮ್ ಹೆಸರುಗಳ ಸಹಿತ ಇಡೀ ಪುಟವನ್ನು ಚೌಕಟ್ಟಿನಲ್ಲಿ ಇರಿಸಿ.
The camera is needed to read your register. | आपका रजिस्टर पढ़ने के लिए कैमरा चाहिए। | ನಿಮ್ಮ ರಿಜಿಸ್ಟರ್ ಓದಲು ಕ್ಯಾಮೆರಾ ಬೇಕು.
Allow camera | कैमरा की अनुमति दें | ಕ್ಯಾಮೆರಾ ಅನುಮತಿಸಿ
Pick a photo instead | इसके बजाय फ़ोटो चुनें | ಬದಲಿಗೆ ಫೋಟೋ ಆರಿಸಿ
Page {}, {} rows so far | पन्ना {}, अब तक {} पंक्तियाँ | ಪುಟ {}, ಇಲ್ಲಿಯವರೆಗೆ {} ಸಾಲುಗಳು
Page 1 | पन्ना 1 | ಪುಟ 1
Too dark | बहुत अँधेरा | ತುಂಬಾ ಕತ್ತಲು
Glare | चमक | ಹೊಳಪು
Pick a photo | फ़ोटो चुनें | ಫೋಟೋ ಆರಿಸಿ
Too dark — turn on the torch | बहुत अँधेरा — टॉर्च जलाएँ | ತುಂಬಾ ಕತ್ತಲು — ಟಾರ್ಚ್ ಆನ್ ಮಾಡಿ
Glare on the page — tilt it a little | पन्ने पर चमक — थोड़ा तिरछा करें | ಪುಟದ ಮೇಲೆ ಹೊಳಪು — ಸ್ವಲ್ಪ ಓರೆ ಮಾಡಿ
Too blurry — hold the phone still | धुंधला है — फ़ोन स्थिर रखें | ಮಸುಕಾಗಿದೆ — ಫೋನ್ ಅಲ್ಲಾಡದಂತೆ ಹಿಡಿಯಿರಿ
Move a little closer | थोड़ा पास आएँ | ಸ್ವಲ್ಪ ಹತ್ತಿರ ಬನ್ನಿ
Found {} words — tap to read the page | {} शब्द मिले — पन्ना पढ़ने के लिए टैप करें | {} ಪದಗಳು ಸಿಕ್ಕಿವೆ — ಪುಟ ಓದಲು ಟ್ಯಾಪ್ ಮಾಡಿ
Reading every row | हर पंक्ति पढ़ी जा रही है | ಪ್ರತಿ ಸಾಲನ್ನು ಓದಲಾಗುತ್ತಿದೆ
Twice, with two reading models, on this phone | दो बार, दो पढ़ने वाले मॉडल से, इसी फ़ोन पर | ಎರಡು ಬಾರಿ, ಎರಡು ಓದುವ ಮಾದರಿಗಳಿಂದ, ಈ ಫೋನಿನಲ್ಲೇ

# --- building
List | सूची | ಪಟ್ಟಿ
Form | फ़ॉर्म | ಫಾರ್ಮ್
Total | कुल | ಒಟ್ಟು
Reminder | रिमाइंडर | ಜ್ಞಾಪನೆ
NFC tag | NFC टैग | NFC ಟ್ಯಾಗ್
Fingerprint | फ़िंगरप्रिंट | ಬೆರಳಚ್ಚು
Changing {} | {} बदल रहे हैं | {} ಬದಲಿಸಲಾಗುತ್ತಿದೆ
Building on this phone | इसी फ़ोन पर बन रहा है | ಈ ಫೋನಿನಲ್ಲೇ ತಯಾರಾಗುತ್ತಿದೆ
Making the change… | बदलाव हो रहा है… | ಬದಲಾವಣೆ ಮಾಡಲಾಗುತ್ತಿದೆ…
Building {}… | {} बन रहा है… | {} ತಯಾರಾಗುತ್ತಿದೆ…
Change made | बदलाव हो गया | ಬದಲಾವಣೆ ಆಯಿತು
{} is ready | {} तैयार है | {} ಸಿದ್ಧವಾಗಿದೆ
Read the register | रजिस्टर पढ़ा | ರಿಜಿಸ್ಟರ್ ಓದಲಾಯಿತು
Understood the change | बदलाव समझा | ಬದಲಾವಣೆ ಅರ್ಥವಾಯಿತು
Understood the request | अनुरोध समझा | ವಿನಂತಿ ಅರ್ಥವಾಯಿತು
Updated the app plan | ऐप का प्लान बदला | ಆ್ಯಪ್ ಯೋಜನೆ ನವೀಕರಿಸಲಾಗಿದೆ
Wrote the app plan | ऐप का प्लान लिखा | ಆ್ಯಪ್ ಯೋಜನೆ ಬರೆಯಲಾಗಿದೆ
Assembled ready-made parts | तैयार हिस्से जोड़े | ಸಿದ್ಧ ಭಾಗಗಳನ್ನು ಜೋಡಿಸಲಾಗಿದೆ
Testing it like a user | उपयोगकर्ता की तरह जाँच रहे हैं | ಬಳಕೆದಾರರಂತೆ ಪರೀಕ್ಷಿಸಲಾಗುತ್ತಿದೆ
Tested: {} of {} checks passed | जाँचा गया: {2} में से {1} जाँच पास | ಪರೀಕ್ಷಿಸಲಾಗಿದೆ: {2} ರಲ್ಲಿ {1} ಪರಿಶೀಲನೆಗಳು ಪಾಸ್
Corrected by the tester: {} | टेस्टर ने सुधारा: {} | ಪರೀಕ್ಷಕ ಸರಿಪಡಿಸಿದೆ: {}
Changed | बदला | ಬದಲಾಯಿತು
Tested | जाँचा | ಪರೀಕ್ಷಿತ
Done. {} entries kept. | हो गया। {} एंट्री रखी गईं। | ಆಯಿತು. {} ನಮೂದುಗಳು ಉಳಿದಿವೆ.
Your app is saved on this phone. | आपका ऐप इस फ़ोन पर सेव है। | ನಿಮ್ಮ ಆ್ಯಪ್ ಈ ಫೋನಿನಲ್ಲಿ ಉಳಿಸಲಾಗಿದೆ.
Saved, with {} check(s) to look at. | सेव हुआ, {} जाँच देखनी हैं। | ಉಳಿಸಲಾಗಿದೆ, {} ಪರಿಶೀಲನೆ ನೋಡಬೇಕು.
Reminders are set on the phone's alarm clock and work with no internet. | रिमाइंडर फ़ोन की अलार्म घड़ी पर लगे हैं और बिना इंटरनेट चलते हैं। | ಜ್ಞಾಪನೆಗಳನ್ನು ಫೋನಿನ ಅಲಾರಂನಲ್ಲಿ ಹೊಂದಿಸಲಾಗಿದೆ, ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಕೆಲಸ ಮಾಡುತ್ತವೆ.
You can undo this change from the app's menu. | यह बदलाव ऐप के मेन्यू से वापस ले सकते हैं। | ಈ ಬದಲಾವಣೆಯನ್ನು ಆ್ಯಪ್‌ನ ಮೆನುವಿನಿಂದ ರದ್ದುಗೊಳಿಸಬಹುದು.
Add entries, change it by voice any time. | एंट्री जोड़ें, जब चाहें आवाज़ से बदलें। | ನಮೂದುಗಳನ್ನು ಸೇರಿಸಿ, ಯಾವಾಗ ಬೇಕಾದರೂ ಧ್ವನಿಯಿಂದ ಬದಲಿಸಿ.
Back to the app | ऐप पर वापस | ಆ್ಯಪ್‌ಗೆ ಹಿಂತಿರುಗಿ
Open the app | ऐप खोलें | ಆ್ಯಪ್ ತೆರೆಯಿರಿ

# --- test report
Test report for {} | {} की टेस्ट रिपोर्ट | {} ಪರೀಕ್ಷಾ ವರದಿ
Built-in tester | अंदर का टेस्टर | ಒಳಗಿನ ಪರೀಕ್ಷಕ
Not tested yet | अभी जाँचा नहीं | ಇನ್ನೂ ಪರೀಕ್ಷಿಸಿಲ್ಲ
{} of {} checks passed | {2} में से {1} जाँच पास | {2} ರಲ್ಲಿ {1} ಪರಿಶೀಲನೆಗಳು ಪಾಸ್
Run the tests again on today's data | आज के डेटा पर फिर से जाँचें | ಇಂದಿನ ಡೇಟಾದಲ್ಲಿ ಮತ್ತೆ ಪರೀಕ್ಷಿಸಿ
This app | यह ऐप | ಈ ಆ್ಯಪ್
Made | बना | ಮಾಡಿದ್ದು
From a scanned register | स्कैन किए रजिस्टर से | ಸ್ಕ್ಯಾನ್ ಮಾಡಿದ ರಿಜಿಸ್ಟರ್‌ನಿಂದ
By voice | आवाज़ से | ಧ್ವನಿಯಿಂದ
Entries | एंट्री | ನಮೂದುಗಳು
Earlier versions kept | पुराने संस्करण रखे | ಹಿಂದಿನ ಆವೃತ್ತಿಗಳು ಉಳಿದಿವೆ
NFC tags linked | जुड़े NFC टैग | ಜೋಡಿಸಿದ NFC ಟ್ಯಾಗ್‌ಗಳು
Sounds taught | सिखाई गई आवाज़ें | ಕಲಿಸಿದ ಧ್ವನಿಗಳು
Next reminder | अगला रिमाइंडर | ಮುಂದಿನ ಜ್ಞಾಪನೆ
The app plan | ऐप का प्लान | ಆ್ಯಪ್ ಯೋಜನೆ
The language engine only fills this short plan. The phone builds the app from tested parts, so it can't produce broken code. | भाषा इंजन बस यह छोटा प्लान भरता है। फ़ोन जाँचे हुए हिस्सों से ऐप बनाता है, इसलिए टूटा कोड नहीं बन सकता। | ಭಾಷಾ ಎಂಜಿನ್ ಈ ಚಿಕ್ಕ ಯೋಜನೆಯನ್ನು ಮಾತ್ರ ತುಂಬುತ್ತದೆ. ಫೋನ್ ಪರೀಕ್ಷಿತ ಭಾಗಗಳಿಂದ ಆ್ಯಪ್ ಮಾಡುತ್ತದೆ, ಆದ್ದರಿಂದ ಮುರಿದ ಕೋಡ್ ಬರುವುದಿಲ್ಲ.
Saves a complete entry | पूरी एंट्री सेव करता है | ಪೂರ್ಣ ನಮೂದನ್ನು ಉಳಿಸುತ್ತದೆ
3 test entries accepted | 3 टेस्ट एंट्री स्वीकार | 3 ಪರೀಕ್ಷಾ ನಮೂದುಗಳು ಸ್ವೀಕೃತ
Refuses an entry without {} | {} के बिना एंट्री नहीं लेता | {} ಇಲ್ಲದ ನಮೂದನ್ನು ನಿರಾಕರಿಸುತ್ತದೆ
Shows: "{}" | दिखाता है: "{}" | ತೋರಿಸುತ್ತದೆ: "{}"
{} could be left empty | {} खाली छोड़ा जा सकता था | {} ಖಾಲಿ ಬಿಡಬಹುದಿತ್ತು
Refuses letters in {} | {} में अक्षर नहीं लेता | {} ನಲ್ಲಿ ಅಕ್ಷರಗಳನ್ನು ನಿರಾಕರಿಸುತ್ತದೆ
Accepted "4S0 abc" | "4S0 abc" स्वीकार कर लिया | "4S0 abc" ಸ್ವೀಕರಿಸಿತು
Handles very long text | बहुत लंबा टेक्स्ट संभालता है | ತುಂಬಾ ಉದ್ದದ ಪಠ್ಯವನ್ನು ನಿಭಾಯಿಸುತ್ತದೆ
100 letters kept, 300 asked to shorten | 100 अक्षर रखे, 300 को छोटा करने को कहा | 100 ಅಕ್ಷರ ಉಳಿಸಿದೆ, 300 ಚಿಕ್ಕದಾಗಿಸಲು ಕೇಳಿದೆ
Long text not limited | लंबे टेक्स्ट की सीमा नहीं | ಉದ್ದದ ಪಠ್ಯಕ್ಕೆ ಮಿತಿ ಇಲ್ಲ
Reads dates like 18-12 and 20 Dec | 18-12 और 20 Dec जैसी तारीखें पढ़ता है | 18-12 ಮತ್ತು 20 Dec ರೀತಿಯ ದಿನಾಂಕಗಳನ್ನು ಓದುತ್ತದೆ
4 date styles read | 4 तरह की तारीखें पढ़ीं | 4 ರೀತಿಯ ದಿನಾಂಕಗಳನ್ನು ಓದಿದೆ
Could not read {} | {} नहीं पढ़ पाया | {} ಓದಲಾಗಲಿಲ್ಲ
Total adds up | कुल सही जुड़ता है | ಒಟ್ಟು ಸರಿಯಾಗಿದೆ
Total points to a column that is not an amount | कुल ऐसे कॉलम पर है जो रकम नहीं | ಒಟ್ಟು ಮೊತ್ತವಲ್ಲದ ಕಾಲಮ್ ಮೇಲೆ ಇದೆ
Test total {} | टेस्ट कुल {} | ಪರೀಕ್ಷಾ ಒಟ್ಟು {}
Your {} entries add up | आपकी {} एंट्री का जोड़ सही है | ನಿಮ್ಮ {} ನಮೂದುಗಳ ಒಟ್ಟು ಸರಿಯಾಗಿದೆ
{} amounts are not numbers | {} रकम अंक नहीं हैं | {} ಮೊತ್ತಗಳು ಅಂಕಿಗಳಲ್ಲ
Matches the register's written total | रजिस्टर में लिखे कुल से मेल खाता है | ರಿಜಿಸ್ಟರ್‌ನಲ್ಲಿ ಬರೆದ ಒಟ್ಟಿಗೆ ಹೊಂದುತ್ತದೆ
Both {} | दोनों {} | ಎರಡೂ {}
Register says {}, entries add up to {} | रजिस्टर में {}, एंट्री का जोड़ {} | ರಿಜಿಸ್ಟರ್‌ನಲ್ಲಿ {}, ನಮೂದುಗಳ ಒಟ್ಟು {}
Reminder watches a date | रिमाइंडर एक तारीख देखता है | ಜ್ಞಾಪನೆ ಒಂದು ದಿನಾಂಕವನ್ನು ನೋಡುತ್ತದೆ
Reminder has no date column | रिमाइंडर के लिए तारीख कॉलम नहीं | ಜ್ಞಾಪನೆಗೆ ದಿನಾಂಕ ಕಾಲಮ್ ಇಲ್ಲ
Keeps data after closing and reopening | बंद करके खोलने पर डेटा रहता है | ಮುಚ್ಚಿ ತೆರೆದ ನಂತರವೂ ಡೇಟಾ ಉಳಿಯುತ್ತದೆ
Saved and reopened | सेव करके दोबारा खोला | ಉಳಿಸಿ ಮತ್ತೆ ತೆರೆಯಲಾಗಿದೆ
Data changed on reopening | दोबारा खोलने पर डेटा बदल गया | ಮತ್ತೆ ತೆರೆದಾಗ ಡೇಟಾ ಬದಲಾಗಿದೆ
Keeps every existing entry | हर पुरानी एंट्री रखता है | ಎಲ್ಲಾ ಹಳೆಯ ನಮೂದುಗಳನ್ನು ಉಳಿಸುತ್ತದೆ
{} entries kept | {} एंट्री रखी | {} ನಮೂದುಗಳು ಉಳಿದಿವೆ
{} entries would be lost | {} एंट्री खो जातीं | {} ನಮೂದುಗಳು ಕಳೆದುಹೋಗುತ್ತಿದ್ದವು
Made {} required | {} ज़रूरी किया | {} ಕಡ್ಡಾಯ ಮಾಡಲಾಗಿದೆ
Total moved to {} | कुल अब {} पर | ಒಟ್ಟು ಈಗ {} ಮೇಲೆ
Total removed (no amount column) | कुल हटाया (रकम का कॉलम नहीं) | ಒಟ್ಟು ತೆಗೆಯಲಾಗಿದೆ (ಮೊತ್ತದ ಕಾಲಮ್ ಇಲ್ಲ)
Reminder moved to {} | रिमाइंडर अब {} पर | ಜ್ಞಾಪನೆ ಈಗ {} ಮೇಲೆ
Reminder removed (no date column) | रिमाइंडर हटाया (तारीख का कॉलम नहीं) | ಜ್ಞಾಪನೆ ತೆಗೆಯಲಾಗಿದೆ (ದಿನಾಂಕ ಕಾಲಮ್ ಇಲ್ಲ)

# --- fingerprint and reminders
Add a fingerprint in the phone's Settings first. | पहले फ़ोन की सेटिंग्स में फ़िंगरप्रिंट जोड़ें। | ಮೊದಲು ಫೋನಿನ ಸೆಟ್ಟಿಂಗ್ಸ್‌ನಲ್ಲಿ ಬೆರಳಚ್ಚು ಸೇರಿಸಿ.
This phone's fingerprint sensor isn't available. | इस फ़ोन का फ़िंगरप्रिंट सेंसर उपलब्ध नहीं है। | ಈ ಫೋನಿನ ಬೆರಳಚ್ಚು ಸೆನ್ಸರ್ ಲಭ್ಯವಿಲ್ಲ.
The fingerprint lock isn't available on this phone right now. | इस फ़ोन पर अभी फ़िंगरप्रिंट लॉक उपलब्ध नहीं है। | ಈ ಫೋನಿನಲ್ಲಿ ಈಗ ಬೆರಳಚ್ಚು ಲಾಕ್ ಲಭ್ಯವಿಲ್ಲ.
# --- everyday kinds of app
Habit Tracker | आदत ट्रैकर | ಅಭ್ಯಾಸ ಟ್ರ್ಯಾಕರ್
Workout Log | व्यायाम लॉग | ವ್ಯಾಯಾಮ ದಾಖಲೆ
Weight Log | वजन लॉग | ತೂಕದ ದಾಖಲೆ
Health Readings | सेहत की रीडिंग | ಆರೋಗ್ಯ ರೀಡಿಂಗ್
Water Intake | पानी पीना | ನೀರು ಕುಡಿಯುವುದು
Sleep Log | नींद लॉग | ನಿದ್ದೆಯ ದಾಖಲೆ
Diary | डायरी | ದಿನಚರಿ
Study Planner | पढ़ाई प्लानर | ಓದಿನ ಯೋಜನೆ
Shopping List | खरीदारी की लिस्ट | ಶಾಪಿಂಗ್ ಪಟ್ಟಿ
Recipes | रेसिपी | ಅಡುಗೆ ವಿಧಾನಗಳು
Birthdays | जन्मदिन | ಹುಟ್ಟುಹಬ್ಬಗಳು
Watchlist | देखने की लिस्ट | ನೋಡುವ ಪಟ್ಟಿ
Reading List | पढ़ने की लिस्ट | ಓದುವ ಪಟ್ಟಿ
Plant Care | पौधों की देखभाल | ಗಿಡಗಳ ಆರೈಕೆ
Vaccinations | टीकाकरण | ಲಸಿಕೆಗಳು
Pet Care | पालतू की देखभाल | ಸಾಕುಪ್ರಾಣಿ ಆರೈಕೆ
Travel Plan | यात्रा प्लान | ಪ್ರವಾಸ ಯೋಜನೆ
Renewals | रिन्यूअल | ನವೀಕರಣಗಳು
Match Scores | मैच स्कोर | ಪಂದ್ಯದ ಸ್ಕೋರ್
Team Players | टीम के खिलाड़ी | ತಂಡದ ಆಟಗಾರರು
Vehicle Log | गाड़ी लॉग | ವಾಹನ ದಾಖಲೆ
Job Applications | नौकरी के आवेदन | ಉದ್ಯೋಗ ಅರ್ಜಿಗಳು
Leads | लीड | ಲೀಡ್‌ಗಳು
Issues | शिकायतें | ಸಮಸ್ಯೆಗಳು
Investments | निवेश | ಹೂಡಿಕೆಗಳು
Room Bookings | कमरे की बुकिंग | ಕೊಠಡಿ ಬುಕಿಂಗ್
School Transport | स्कूल वाहन | ಶಾಲಾ ವಾಹನ
Blood Donors | रक्तदाता | ರಕ್ತದಾನಿಗಳು
Volunteers | स्वयंसेवक | ಸ್ವಯಂಸೇವಕರು
Rentals | किराये पर | ಬಾಡಿಗೆ ನೀಡಿಕೆ
Gift Register | उपहार रजिस्टर | ಉಡುಗೊರೆ ರಿಜಿಸ್ಟರ್
Guest List | मेहमानों की लिस्ट | ಅತಿಥಿಗಳ ಪಟ್ಟಿ
calculators | कैलकुलेटर | ಕ್ಯಾಲ್ಕುಲೇಟರ್
keeping passwords safe | पासवर्ड सुरक्षित रखना | ಪಾಸ್‌ವರ್ಡ್ ಸುರಕ್ಷಿತವಾಗಿ ಇಡುವುದು
# --- their columns
Habit | आदत | ಅಭ್ಯಾಸ
Exercise | व्यायाम | ವ್ಯಾಯಾಮ
Sets | सेट | ಸೆಟ್
Reps | रेप्स | ರೆಪ್ಸ್
Weight | वजन | ತೂಕ
BP | बीपी | ಬಿಪಿ
Sugar | शुगर | ಸಕ್ಕರೆ
Glasses | गिलास | ಲೋಟ
Slept at | कब सोए | ಮಲಗಿದ್ದು
Woke at | कब उठे | ಎದ್ದದ್ದು
Hours | घंटे | ಗಂಟೆಗಳು
Title | शीर्षक | ಶೀರ್ಷಿಕೆ
Note | नोट | ಟಿಪ್ಪಣಿ
Mood | मूड | ಮನಸ್ಥಿತಿ
Subject | विषय | ವಿಷಯ
Topic | टॉपिक | ಪಾಠ
Marks | अंक | ಅಂಕಗಳು
Bought | खरीदा | ಖರೀದಿಸಿದೆ
Dish | व्यंजन | ಖಾದ್ಯ
Ingredients | सामग्री | ಪದಾರ್ಥಗಳು
Steps | तरीका | ವಿಧಾನ
Time (min) | समय (मिनट) | ಸಮಯ (ನಿಮಿಷ)
Birthday | जन्मदिन | ಹುಟ್ಟುಹಬ್ಬ
Watched | देख लिया | ನೋಡಿದೆ
Rating | रेटिंग | ರೇಟಿಂಗ್
Author | लेखक | ಲೇಖಕ
Finished | पूरी हुई | ಮುಗಿದಿದೆ
Plant | पौधा | ಗಿಡ
Watered on | पानी दिया | ನೀರು ಹಾಕಿದ್ದು
Vaccine | टीका | ಲಸಿಕೆ
Given | लग गया | ಹಾಕಲಾಗಿದೆ
Pet | पालतू | ಸಾಕುಪ್ರಾಣಿ
Care | देखभाल | ಆರೈಕೆ
Cost | खर्च | ವೆಚ್ಚ
Stay | ठहरना | ವಾಸ್ತವ್ಯ
Budget | बजट | ಬಜೆಟ್
Expires | समाप्ति | ಮುಕ್ತಾಯ
Match | मैच | ಪಂದ್ಯ
Score | स्कोर | ಸ್ಕೋರ್
Result | नतीजा | ಫಲಿತಾಂಶ
Role | भूमिका | ಪಾತ್ರ
Odometer (km) | मीटर (किमी) | ಓಡೋಮೀಟರ್ (ಕಿಮೀ)
Company | कंपनी | ಕಂಪನಿ
Applied on | आवेदन तारीख | ಅರ್ಜಿ ದಿನಾಂಕ
Status | स्थिति | ಸ್ಥಿತಿ
Interest | रुचि | ಆಸಕ್ತಿ
Follow up | फॉलो अप | ಮರುಸಂಪರ್ಕ
Issue | समस्या | ಸಮಸ್ಯೆ
Priority | प्राथमिकता | ಆದ್ಯತೆ
Matures on | परिपक्वता | ಮುಕ್ತಾಯ ದಿನಾಂಕ
Started on | शुरू | ಆರಂಭ
Guest | मेहमान | ಅತಿಥಿ
Check-in | चेक-इन | ಚೆಕ್-ಇನ್
Check-out | चेक-आउट | ಚೆಕ್-ಔಟ್
Student | छात्र | ವಿದ್ಯಾರ್ಥಿ
Pickup point | पिकअप जगह | ಹತ್ತುವ ಸ್ಥಳ
Blood group | ब्लड ग्रुप | ರಕ್ತದ ಗುಂಪು
Last donated | पिछला दान | ಕೊನೆಯ ದಾನ
Deposit | जमानत | ಠೇವಣಿ
From | किससे | ಯಾರಿಂದ
Gift | उपहार | ಉಡುಗೊರೆ
Event | मौका | ಸಂದರ್ಭ
Coming | आ रहे हैं | ಬರುತ್ತಾರೆ
Goals | गोल | ಗೋಲುಗಳು
Age | उम्र | ವಯಸ್ಸು
# --- web pages, sharing
Yes | हाँ | ಹೌದು
No | नहीं | ಇಲ್ಲ
Menu | मेनू | ಮೆನು
Price List | रेट लिस्ट | ದರ ಪಟ್ಟಿ
Catalogue | कैटलॉग | ಕ್ಯಾಟಲಾಗ್
Services | सेवाएँ | ಸೇವೆಗಳು
Timetable | टाइम टेबल | ವೇಳಾಪಟ್ಟಿ
Event Schedule | कार्यक्रम सूची | ಕಾರ್ಯಕ್ರಮ ಪಟ್ಟಿ
Available | उपलब्ध | ಲಭ್ಯವಿದೆ
Product | सामान | ಉತ್ಪನ್ನ
Day | दिन | ದಿನ
Time | समय | ಸಮಯ
Teacher | शिक्षक | ಶಿಕ್ಷಕರು
In stock | स्टॉक में | ಸ್ಟಾಕ್‌ನಲ್ಲಿದೆ
Web page | वेब पेज | ವೆಬ್ ಪುಟ
Share as PDF | PDF में भेजें | PDF ಆಗಿ ಹಂಚಿಕೊಳ್ಳಿ
Share as spreadsheet | स्प्रेडशीट में भेजें | ಸ್ಪ್ರೆಡ್‌ಶೀಟ್ ಆಗಿ ಹಂಚಿಕೊಳ್ಳಿ
Share {} | {} भेजें | {} ಹಂಚಿಕೊಳ್ಳಿ
Open page | पेज खोलें | ಪುಟ ತೆರೆಯಿರಿ
Share page | पेज भेजें | ಪುಟ ಹಂಚಿಕೊಳ್ಳಿ
Opens in any browser, no internet needed | किसी भी ब्राउज़र में खुलता है, इंटरनेट नहीं चाहिए | ಯಾವುದೇ ಬ್ರೌಸರ್‌ನಲ್ಲಿ ತೆರೆಯುತ್ತದೆ, ಇಂಟರ್ನೆಟ್ ಬೇಕಿಲ್ಲ
A page made from these entries. It's a file: it opens in any browser without internet, and you can send it on WhatsApp or Bluetooth. | इन एंट्री से बना एक पेज। यह एक फ़ाइल है: बिना इंटरनेट किसी भी ब्राउज़र में खुलती है, और आप इसे WhatsApp या ब्लूटूथ से भेज सकते हैं। | ಈ ನಮೂದುಗಳಿಂದ ಮಾಡಿದ ಪುಟ. ಇದು ಒಂದು ಫೈಲ್: ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಯಾವುದೇ ಬ್ರೌಸರ್‌ನಲ್ಲಿ ತೆರೆಯುತ್ತದೆ, WhatsApp ಅಥವಾ ಬ್ಲೂಟೂತ್ ಮೂಲಕ ಕಳುಹಿಸಬಹುದು.
About (optional) | परिचय (अगर चाहें) | ಪರಿಚಯ (ಬೇಕಿದ್ದರೆ)
Open 9 to 9, near the bus stand | सुबह 9 से रात 9, बस स्टैंड के पास | ಬೆಳಿಗ್ಗೆ 9 ರಿಂದ ರಾತ್ರಿ 9, ಬಸ್ ನಿಲ್ದಾಣದ ಹತ್ತಿರ
Phone to call (optional) | कॉल के लिए फ़ोन (अगर चाहें) | ಕರೆ ಮಾಡಲು ಫೋನ್ (ಬೇಕಿದ್ದರೆ)
No browser on this phone. Share the page instead. | इस फ़ोन में ब्राउज़र नहीं है। पेज भेज दीजिए। | ಈ ಫೋನಿನಲ್ಲಿ ಬ್ರೌಸರ್ ಇಲ್ಲ. ಪುಟವನ್ನು ಹಂಚಿಕೊಳ್ಳಿ.
Couldn't make the file: {} | फ़ाइल नहीं बन सकी: {} | ಫೈಲ್ ಮಾಡಲಾಗಲಿಲ್ಲ: {}
Not available | उपलब्ध नहीं | ಲಭ್ಯವಿಲ್ಲ
Call | कॉल करें | ಕರೆ ಮಾಡಿ
Updated {} | {} को अपडेट किया | {} ರಂದು ನವೀಕರಿಸಲಾಗಿದೆ
Made on a phone with Offgrid Studio. Works without internet. | Offgrid Studio से फ़ोन पर बना। बिना इंटरनेट चलता है। | Offgrid Studio ಮೂಲಕ ಫೋನಿನಲ್ಲಿ ಮಾಡಲಾಗಿದೆ. ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಕೆಲಸ ಮಾಡುತ್ತದೆ.
Page {} | पेज {} | ಪುಟ {}
Web page made from your entries: it opens in any browser without internet, and you can share it as a file | आपकी एंट्री से वेब पेज: बिना इंटरनेट किसी भी ब्राउज़र में खुलता है, और फ़ाइल की तरह भेजा जा सकता है | ನಿಮ್ಮ ನಮೂದುಗಳಿಂದ ವೆಬ್ ಪುಟ: ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ ಯಾವುದೇ ಬ್ರೌಸರ್‌ನಲ್ಲಿ ತೆರೆಯುತ್ತದೆ, ಫೈಲ್ ಆಗಿ ಹಂಚಿಕೊಳ್ಳಬಹುದು
Kind of app: a list to show on the page | ऐप का प्रकार: पेज पर दिखाने की सूची | ಆ್ಯಪ್ ಪ್ರಕಾರ: ಪುಟದಲ್ಲಿ ತೋರಿಸುವ ಪಟ್ಟಿ
Web page made from the entries | एंट्री से वेब पेज बना | ನಮೂದುಗಳಿಂದ ವೆಬ್ ಪುಟ ಮಾಡಲಾಗಿದೆ
Web page removed | वेब पेज हटाया | ವೆಬ್ ಪುಟ ತೆಗೆಯಲಾಗಿದೆ
Medicine Doses | दवा की खुराक | ಔಷಧಿ ಡೋಸ್
Dose | खुराक | ಡೋಸ್
Start | शुरू | ಆರಂಭ
Taken | ली | ತೆಗೆದುಕೊಂಡಿದೆ
Out of | कुल में से | ಒಟ್ಟು ಅಂಕ
Reorder at | फिर मंगाएँ जब | ಮರು ಆರ್ಡರ್ ಮಟ್ಟ
Similar entries | मिलती-जुलती एंट्री | ಇದೇ ರೀತಿಯ ನಮೂದುಗಳು
Last time: {} on {} | पिछली बार: {2} को {1} | ಕಳೆದ ಬಾರಿ: {2} ರಂದು {1}
Last time: {} | पिछली बार: {} | ಕಳೆದ ಬಾರಿ: {}
Once before | पहले एक बार | ಹಿಂದೆ ಒಮ್ಮೆ
{} times before | पहले {} बार | ಹಿಂದೆ {} ಬಾರಿ
{} in all | कुल {} | ಒಟ್ಟು {}
Usually every {} days | आमतौर पर हर {} दिन | ಸಾಮಾನ್ಯವಾಗಿ ಪ್ರತಿ {} ದಿನಕ್ಕೆ
next about {} | अगला लगभग {} | ಮುಂದಿನದು ಸುಮಾರು {}
Similar entries: shows what you paid before, when, and how often | मिलती-जुलती एंट्री: पहले कितना दिया, कब, और कितनी बार | ಇದೇ ರೀತಿಯ ನಮೂದುಗಳು: ಹಿಂದೆ ಎಷ್ಟು ಪಾವತಿಸಿದಿರಿ, ಯಾವಾಗ, ಎಷ್ಟು ಬಾರಿ
Reminds you the day before a repeat payment is usually due | जो भुगतान बार-बार होता है, उसके आने से एक दिन पहले याद दिलाता है | ಮರುಕಳಿಸುವ ಪಾವತಿ ಬರುವ ಹಿಂದಿನ ದಿನ ನೆನಪಿಸುತ್ತದೆ
Similar entries turned off | मिलती-जुलती एंट्री बंद | ಇದೇ ರೀತಿಯ ನಮೂದುಗಳು ಆಫ್
{} has no web page. | {} का कोई वेब पेज नहीं है। | {} ಗೆ ವೆಬ್ ಪುಟ ಇಲ್ಲ.
{} already shows similar entries: start typing what you paid for, and earlier ones like it appear with the amount and date. | {} पहले से मिलती-जुलती एंट्री दिखाता है: आपने जिसके लिए भुगतान किया वह लिखना शुरू करें, वैसी पुरानी एंट्री रकम और तारीख के साथ दिखेंगी। | {} ಈಗಾಗಲೇ ಹೋಲುವ ನಮೂದುಗಳನ್ನು ತೋರಿಸುತ್ತದೆ: ನೀವು ಪಾವತಿಸಿದ್ದನ್ನು ಬರೆಯಲು ಶುರು ಮಾಡಿ, ಅಂತಹ ಹಳೆಯ ನಮೂದುಗಳು ಮೊತ್ತ ಮತ್ತು ದಿನಾಂಕದೊಂದಿಗೆ ಕಾಣುತ್ತವೆ.
{} doesn't show similar entries. | {} मिलती-जुलती एंट्री नहीं दिखाता। | {} ಹೋಲುವ ನಮೂದುಗಳನ್ನು ತೋರಿಸುವುದಿಲ್ಲ.
Saved. Next time you pay for something like this, you'll see what you paid and when. | सेव हो गया। अगली बार ऐसा ही भुगतान करने पर आप देखेंगे कि पहले कितना और कब दिया था। | ಉಳಿಸಲಾಗಿದೆ. ಮುಂದಿನ ಬಾರಿ ಇಂತಹದಕ್ಕೆ ಪಾವತಿಸಿದಾಗ, ಹಿಂದೆ ಎಷ್ಟು ಮತ್ತು ಯಾವಾಗ ಕೊಟ್ಟಿದ್ದೀರಿ ಎಂದು ಕಾಣುತ್ತದೆ.
Nothing like this before. Next time, you'll see what you paid and when. | पहले ऐसा कुछ नहीं। अगली बार आप देखेंगे कि कितना और कब दिया था। | ಹಿಂದೆ ಇಂತಹದು ಇಲ್ಲ. ಮುಂದಿನ ಬಾರಿ ಎಷ್ಟು ಮತ್ತು ಯಾವಾಗ ಕೊಟ್ಟಿದ್ದೀರಿ ಎಂದು ಕಾಣುತ್ತದೆ.
{} already has a web page. Open it from the app. | {} का वेब पेज पहले से है। उसे ऐप से खोलें। | {} ಗೆ ಈಗಾಗಲೇ ವೆಬ್ ಪುಟ ಇದೆ. ಆ್ಯಪ್‌ನಿಂದ ತೆರೆಯಿರಿ.
Not yet | अभी नहीं | ಇನ್ನೂ ಇಲ್ಲ
No. | क्र. | ಸಂ.
Install as separate app | अलग ऐप की तरह इंस्टॉल करें | ಪ್ರತ್ಯೇಕ ಆ್ಯಪ್ ಆಗಿ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ
Install {} as a separate app | {} को अलग ऐप की तरह इंस्टॉल करें | {} ಅನ್ನು ಪ್ರತ್ಯೇಕ ಆ್ಯಪ್ ಆಗಿ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ
{} is installed | {} इंस्टॉल हो गया | {} ಇನ್‌ಸ್ಟಾಲ್ ಆಗಿದೆ
Couldn't install {} | {} इंस्टॉल नहीं हो सका | {} ಇನ್‌ಸ್ಟಾಲ್ ಆಗಲಿಲ್ಲ
{} gets its own icon on the phone, opens on its own, and is changed from inside itself. Your entries so far go with it. No internet is used. | {} को फ़ोन पर अपना आइकन मिलेगा, यह अपने आप खुलेगा और इसमें बदलाव इसी के अंदर से होंगे। अब तक की एंट्री साथ जाएँगी। इंटरनेट का उपयोग नहीं होता। | {} ಗೆ ಫೋನ್‌ನಲ್ಲಿ ತನ್ನದೇ ಐಕಾನ್ ಸಿಗುತ್ತದೆ, ತಾನೇ ತೆರೆಯುತ್ತದೆ, ಬದಲಾವಣೆಗಳನ್ನು ಅದರೊಳಗಿನಿಂದಲೇ ಮಾಡಬಹುದು. ಇಲ್ಲಿಯವರೆಗಿನ ನಮೂದುಗಳು ಜೊತೆಗೆ ಹೋಗುತ್ತವೆ. ಇಂಟರ್ನೆಟ್ ಬಳಸುವುದಿಲ್ಲ.
{} is already on this phone as its own app. Install again to update it with the latest changes from here. | {} इस फ़ोन पर पहले से अलग ऐप के रूप में है। यहाँ के नए बदलाव भेजने के लिए फिर से इंस्टॉल करें। | {} ಈಗಾಗಲೇ ಈ ಫೋನ್‌ನಲ್ಲಿ ಪ್ರತ್ಯೇಕ ಆ್ಯಪ್ ಆಗಿದೆ. ಇಲ್ಲಿನ ಹೊಸ ಬದಲಾವಣೆಗಳೊಂದಿಗೆ ಅಪ್‌ಡೇಟ್ ಮಾಡಲು ಮತ್ತೆ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ.
To put the app on the phone, allow Offgrid Studio to install apps. This is asked only once. | ऐप को फ़ोन पर रखने के लिए Offgrid Studio को ऐप इंस्टॉल करने की अनुमति दें। यह सिर्फ़ एक बार पूछा जाता है। | ಆ್ಯಪ್ ಅನ್ನು ಫೋನ್‌ಗೆ ಹಾಕಲು Offgrid Studio ಗೆ ಆ್ಯಪ್ ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಲು ಅನುಮತಿಸಿ. ಇದನ್ನು ಒಮ್ಮೆ ಮಾತ್ರ ಕೇಳಲಾಗುತ್ತದೆ.
Making {}… | {} बन रहा है… | {} ತಯಾರಾಗುತ್ತಿದೆ…
Installing… | इंस्टॉल हो रहा है… | ಇನ್‌ಸ್ಟಾಲ್ ಆಗುತ್ತಿದೆ…
Find it in your apps. It keeps its own entries. | इसे अपने ऐप्स में ढूँढें। इसकी एंट्री इसी में रहती हैं। | ನಿಮ್ಮ ಆ್ಯಪ್‌ಗಳಲ್ಲಿ ಹುಡುಕಿ. ಅದರ ನಮೂದುಗಳು ಅದರಲ್ಲೇ ಇರುತ್ತವೆ.
Install | इंस्टॉल करें | ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ
Update | अपडेट करें | ಅಪ್‌ಡೇಟ್ ಮಾಡಿ
Allow | अनुमति दें | ಅನುಮತಿಸಿ
Open | खोलें | ತೆರೆಯಿರಿ
Close | बंद करें | ಮುಚ್ಚಿ
This copy of Offgrid Studio was installed in parts and can't be copied. | Offgrid Studio की यह कॉपी हिस्सों में इंस्टॉल हुई थी, इसलिए इसकी कॉपी नहीं बन सकती। | Offgrid Studio ಯ ಈ ಪ್ರತಿ ಭಾಗಗಳಲ್ಲಿ ಇನ್‌ಸ್ಟಾಲ್ ಆಗಿದೆ, ಹಾಗಾಗಿ ನಕಲು ಮಾಡಲು ಆಗುವುದಿಲ್ಲ.
"""

    /** Words of the new kinds (calculator, counter, timer, quiz, checklist): a table of its own, a class-file string holds at most 64 KB. */
    private const val TABLE4 = """
GST to pay | देय जीएसटी | ಕಟ್ಟಬೇಕಾದ ಜಿಎಸ್ಟಿ
Profit % after GST | जीएसटी के बाद मुनाफा % | ಜಿಎಸ್ಟಿ ನಂತರ ಲಾಭ %
Income | आमदनी | ಆದಾಯ
Total pay | कुल वेतन | ಒಟ್ಟು ಸಂಬಳ
Days worked | काम के दिन | ಕೆಲಸದ ದಿನಗಳು
Daily wage | रोज़ की मजदूरी | ದಿನಗೂಲಿ
Flavour | फ्लेवर | ಫ್ಲೇವರ್
Profit & GST Calculator | मुनाफा और जीएसटी कैलकुलेटर | ಲಾಭ ಮತ್ತು ಜಿಎಸ್ಟಿ ಕ್ಯಾಲ್ಕುಲೇಟರ್
GST | जीएसटी | ಜಿಎಸ್ಟಿ
Total with GST | जीएसटी सहित कुल | ಜಿಎಸ್ಟಿ ಸೇರಿ ಒಟ್ಟು
GST on {} | {} पर जीएसटी | {} ಮೇಲೆ ಜಿಎಸ್ಟಿ
{} with GST | जीएसटी सहित {} | ಜಿಎಸ್ಟಿ ಸೇರಿ {}
Discount % | छूट % | ರಿಯಾಯಿತಿ %
Shop Accounts | दुकान का हिसाब | ಅಂಗಡಿ ಲೆಕ್ಕ
Say the choices for {}, like: "add a {} dropdown with Small, Medium and Large". | {} के विकल्प बोलें, जैसे: "Small, Medium और Large वाला {} ड्रॉपडाउन जोड़ो"। | {} ಆಯ್ಕೆಗಳನ್ನು ಹೇಳಿ, ಹೀಗೆ: "Small, Medium ಮತ್ತು Large ಇರುವ {} ಡ್ರಾಪ್‌ಡೌನ್ ಸೇರಿಸಿ".
{} has no amount to work GST out on. Say "add amount" first. | {} में जीएसटी निकालने के लिए कोई रकम नहीं है। पहले "रकम जोड़ो" कहें। | {} ನಲ್ಲಿ ಜಿಎಸ್ಟಿ ಲೆಕ್ಕಕ್ಕೆ ಮೊತ್ತ ಇಲ್ಲ. ಮೊದಲು "ಮೊತ್ತ ಸೇರಿಸಿ" ಎನ್ನಿ.
{} already works out the GST on {}. | {} पहले से {} पर जीएसटी निकालता है। | {} ಈಗಾಗಲೇ {} ಮೇಲಿನ ಜಿಎಸ್ಟಿ ಲೆಕ್ಕ ಮಾಡುತ್ತದೆ.
{} now starts at {} in each new entry | हर नई एंट्री में {} अब {} से शुरू होगा | ಪ್ರತಿ ಹೊಸ ನಮೂದಿನಲ್ಲಿ {} ಈಗ {} ಇಂದ ಆರಂಭ
{} has no default now | {} में अब पहले से कुछ नहीं भरा जाएगा | {} ನಲ್ಲಿ ಈಗ ಮೊದಲೇ ಏನೂ ತುಂಬುವುದಿಲ್ಲ
{} is worked out by itself, so it has no default. | {} अपने आप निकलता है, इसलिए इसमें पहले से कुछ नहीं भरता। | {} ತಾನೇ ಲೆಕ್ಕವಾಗುತ್ತದೆ, ಹಾಗಾಗಿ ಮೊದಲೇ ತುಂಬುವ ಮೌಲ್ಯ ಇಲ್ಲ.
Say the value to start {} at, like: "set {} default to 18". | {} किस मान से शुरू हो, बताएं, जैसे: "{} डिफ़ॉल्ट 18 करो"। | {} ಯಾವ ಮೌಲ್ಯದಿಂದ ಆರಂಭವಾಗಬೇಕು ಹೇಳಿ, ಹೀಗೆ: "{} ಡೀಫಾಲ್ಟ್ 18 ಮಾಡಿ".
{} already starts at {}. | {} पहले से {} से शुरू होता है। | {} ಈಗಾಗಲೇ {} ಇಂದ ಆರಂಭವಾಗುತ್ತದೆ.
Say which column starts with a value, like: "set GST % default to 18". The columns are: {}. | बताएं किस कॉलम में पहले से मान भरना है, जैसे: "जीएसटी % डिफ़ॉल्ट 18 करो"। कॉलम हैं: {}। | ಯಾವ ಕಾಲಮ್‌ನಲ್ಲಿ ಮೊದಲೇ ಮೌಲ್ಯ ಇರಬೇಕು ಹೇಳಿ, ಹೀಗೆ: "ಜಿಎಸ್ಟಿ % ಡೀಫಾಲ್ಟ್ 18 ಮಾಡಿ". ಕಾಲಮ್‌ಗಳು: {}.
Column {} replaced by {} (its old entries are kept and come back if you undo) | कॉलम {} की जगह {} (पुरानी एंट्री रखी हैं, वापस लेने पर लौट आएँगी) | ಕಾಲಮ್ {} ಬದಲು {} (ಹಳೆಯ ನಮೂದುಗಳು ಉಳಿದಿವೆ, ರದ್ದುಗೊಳಿಸಿದರೆ ಮರಳುತ್ತವೆ)
Worked out from {} instead of {} | अब {} से निकलेगा, {} से नहीं | ಈಗ {} ಇಂದ ಲೆಕ್ಕ, {} ಇಂದ ಅಲ್ಲ
{} needed {}, so it is hidden too | {} के लिए {} चाहिए था, इसलिए वह भी छिपाया | {} ಗೆ {} ಬೇಕಿತ್ತು, ಅದನ್ನೂ ಮರೆಮಾಡಲಾಗಿದೆ
{} needed {}, so they are hidden too | {} के लिए {} चाहिए था, इसलिए वे भी छिपाए | {} ಗೆ {} ಬೇಕಿತ್ತು, ಅವುಗಳನ್ನೂ ಮರೆಮಾಡಲಾಗಿದೆ
{} now worked out without {} | {} अब {} के बिना निकलेगा | {} ಈಗ {} ಇಲ್ಲದೆ ಲೆಕ್ಕವಾಗುತ್ತದೆ
Sale amount | बिक्री की रकम | ಮಾರಾಟದ ಮೊತ್ತ
What | क्या | ಏನು
How many | कितने | ಎಷ್ಟು
Money | पैसे | ಹಣ
Loss | घाटा | ನಷ್ಟ
Answers show here as you write | लिखते ही जवाब यहाँ दिखेंगे | ಬರೆಯುತ್ತಿದ್ದಂತೆ ಉತ್ತರಗಳು ಇಲ್ಲಿ ಕಾಣುತ್ತವೆ
{} is more than {} | {} {} से ज़्यादा है | {} {} ಗಿಂತ ಹೆಚ್ಚಿದೆ
GST % | जीएसटी % | ಜಿಎಸ್ಟಿ %
GST on profit | मुनाफ़े पर जीएसटी | ಲಾಭದ ಮೇಲೆ ಜಿಎಸ್ಟಿ
Profit after GST | जीएसटी के बाद मुनाफ़ा | ಜಿಎಸ್ಟಿ ನಂತರದ ಲಾಭ
Each one keeps its own entries. Android asks before removing each. | हर एक में उसकी अपनी एंट्री हैं। हटाने से पहले Android हर एक के लिए पूछेगा। | ಪ್ರತಿಯೊಂದರಲ್ಲೂ ಅದರದೇ ನಮೂದುಗಳಿವೆ. ತೆಗೆಯುವ ಮುನ್ನ Android ಪ್ರತಿಯೊಂದಕ್ಕೂ ಕೇಳುತ್ತದೆ.
Still on the phone after you deleted them here: {} | यहाँ से हटाने के बाद भी फ़ोन पर हैं: {} | ಇಲ್ಲಿ ಅಳಿಸಿದ ಮೇಲೂ ಫೋನಿನಲ್ಲಿವೆ: {}
Add a question and its answer, then practise here. | एक सवाल और उसका जवाब जोड़ें, फिर यहाँ अभ्यास करें। | ಒಂದು ಪ್ರಶ್ನೆ ಮತ್ತು ಅದರ ಉತ್ತರ ಸೇರಿಸಿ, ನಂತರ ಇಲ್ಲಿ ಅಭ್ಯಾಸ ಮಾಡಿ.
{} questions ready | {} सवाल तैयार | {} ಪ್ರಶ್ನೆಗಳು ಸಿದ್ಧ
All correct! | सब सही! | ಎಲ್ಲವೂ ಸರಿ!
Calculator | कैलकुलेटर | ಕ್ಯಾಲ್ಕುಲೇಟರ್
Checklist | चेकलिस्ट | ಪರಿಶೀಲನಾ ಪಟ್ಟಿ
Checklist, clears every morning | चेकलिस्ट, हर सुबह साफ़ होती है | ಪರಿಶೀಲನಾ ಪಟ್ಟಿ, ಪ್ರತಿ ಬೆಳಿಗ್ಗೆ ಖಾಲಿಯಾಗುತ್ತದೆ
Clear | साफ़ करें | ಅಳಿಸಿ
Count | गिनती | ಎಣಿಕೆ
Countdown timer | उलटी गिनती टाइमर | ಕೌಂಟ್‌ಡೌನ್ ಟೈಮರ್
Counter | काउंटर | ಕೌಂಟರ್
Go on | जारी रखें | ಮುಂದುವರಿಸಿ
I knew it | मुझे पता था | ನನಗೆ ಗೊತ್ತಿತ್ತು
Keep time | समय रखें | ಸಮಯ ಇಡಿ
Kept below | नीचे रखा गया | ಕೆಳಗೆ ಇಡಲಾಗಿದೆ
Lap | चक्कर | ಸುತ್ತು
Nothing saved yet | अभी कुछ सहेजा नहीं गया | ಇನ್ನೂ ಏನೂ ಉಳಿಸಿಲ್ಲ
Pause | रोकें | ವಿರಾಮ
Practise missed | छूटे हुए का अभ्यास | ತಪ್ಪಿದವುಗಳ ಅಭ್ಯಾಸ
Practise the one you missed to learn it. | जो एक छूट गया, उसे सीखने के लिए अभ्यास करें। | ತಪ್ಪಿದ ಒಂದನ್ನು ಕಲಿಯಲು ಅಭ್ಯಾಸ ಮಾಡಿ.
Practise the {} you missed to learn them. | जो {} छूट गए, उन्हें सीखने के लिए अभ्यास करें। | ತಪ್ಪಿದ {} ಕಲಿಯಲು ಅಭ್ಯಾಸ ಮಾಡಿ.
Practise | अभ्यास करें | ಅಭ್ಯಾಸ ಮಾಡಿ
Question {} of {} | सवाल {1} / {2} | ಪ್ರಶ್ನೆ {1} / {2}
Score: {} of {} | स्कोर: {2} में से {1} | ಅಂಕ: {2} ರಲ್ಲಿ {1}
Quiz practice | क्विज़ अभ्यास | ಕ್ವಿಜ್ ಅಭ್ಯಾಸ
Reset | फिर से शुरू | ಮರುಹೊಂದಿಸಿ
Save count | गिनती सहेजें | ಎಣಿಕೆ ಉಳಿಸಿ
Save this | इसे सहेजें | ಇದನ್ನು ಉಳಿಸಿ
Saved below | नीचे सहेजा गया | ಕೆಳಗೆ ಉಳಿಸಲಾಗಿದೆ
Saved below, counting from 0 again | नीचे सहेजा गया, फिर से 0 से गिनती | ಕೆಳಗೆ ಉಳಿಸಲಾಗಿದೆ, ಮತ್ತೆ 0 ಯಿಂದ ಎಣಿಕೆ
Show answer | जवाब दिखाएँ | ಉತ್ತರ ತೋರಿಸಿ
Stopwatch | स्टॉपवॉच | ಸ್ಟಾಪ್‌ವಾಚ್
Ticks clear every morning | टिक हर सुबह हट जाते हैं | ಟಿಕ್‌ಗಳು ಪ್ರತಿ ಬೆಳಿಗ್ಗೆ ತೆರವಾಗುತ್ತವೆ
Time is up | समय पूरा हुआ | ಸಮಯ ಮುಗಿಯಿತು
Today: {} of {} done | आज: {2} में से {1} पूरे | ಇಂದು: {2} ರಲ್ಲಿ {1} ಮುಗಿದಿದೆ
{} of {} done | {2} में से {1} पूरे | {2} ರಲ್ಲಿ {1} ಮುಗಿದಿದೆ
What you keep shows up here. | जो आप रखेंगे, वह यहाँ दिखेगा। | ನೀವು ಇಡುವುದು ಇಲ್ಲಿ ಕಾಣುತ್ತದೆ.
{} is now a dropdown: {} | {1} अब ड्रॉपडाउन है: {2} | {1} ಈಗ ಡ್ರಾಪ್‌ಡೌನ್ ಆಗಿದೆ: {2}
Old entries keep what they had | पुरानी एंट्री में जो था वही रहेगा | ಹಳೆಯ ನಮೂದುಗಳಲ್ಲಿ ಇದ್ದದ್ದೇ ಉಳಿಯುತ್ತದೆ
{} choices: {} | {1} के विकल्प: {2} | {1} ಆಯ್ಕೆಗಳು: {2}
New dropdown: {} ({}) | नया ड्रॉपडाउन: {} ({}) | ಹೊಸ ಡ್ರಾಪ್‌ಡೌನ್: {} ({})
{} has no such choice. Its choices are: {}. | {1} में ऐसा कोई विकल्प नहीं है। इसके विकल्प: {2}। | {1} ನಲ್ಲಿ ಅಂಥ ಆಯ್ಕೆ ಇಲ್ಲ. ಇದರ ಆಯ್ಕೆಗಳು: {2}.
{} already has {}. | {1} में {2} पहले से है। | {1} ನಲ್ಲಿ {2} ಈಗಾಗಲೇ ಇದೆ.
A dropdown needs at least one choice. {} keeps {}. | ड्रॉपडाउन में कम से कम एक विकल्प चाहिए। {1} में {2} रहेगा। | ಡ್ರಾಪ್‌ಡೌನ್‌ಗೆ ಕನಿಷ್ಠ ಒಂದು ಆಯ್ಕೆ ಬೇಕು. {1} ನಲ್ಲಿ {2} ಉಳಿಯುತ್ತದೆ.
Say the choices for the dropdown, like: "make {} a dropdown with Short and T-shirt". | ड्रॉपडाउन के विकल्प बोलें, जैसे: "{} को Short और T-shirt वाला ड्रॉपडाउन बनाओ"। | ಡ್ರಾಪ್‌ಡೌನ್‌ನ ಆಯ್ಕೆಗಳನ್ನು ಹೇಳಿ, ಹೀಗೆ: "{} ಅನ್ನು Short ಮತ್ತು T-shirt ಇರುವ ಡ್ರಾಪ್‌ಡೌನ್ ಮಾಡಿ".
{} already has a {} column. Say "make {} a dropdown with {}". | {1} में {2} कॉलम पहले से है। बोलें: "{3} को {4} वाला ड्रॉपडाउन बनाओ"। | {1} ನಲ್ಲಿ {2} ಕಾಲಮ್ ಈಗಾಗಲೇ ಇದೆ. ಹೀಗೆ ಹೇಳಿ: "{3} ಅನ್ನು {4} ಇರುವ ಡ್ರಾಪ್‌ಡೌನ್ ಮಾಡಿ".
Pick one: {} | एक चुनें: {} | ಒಂದನ್ನು ಆರಿಸಿ: {}
Choice | विकल्प | ಆಯ್ಕೆ
{} names each entry in {}, so it stays. To change it, say "rename {} to Product" or "make {} a dropdown with Short and T-shirt". | {2} में हर एंट्री का नाम {1} से है, इसलिए यह रहेगा। बदलने के लिए बोलें: "{3} का नाम Product करो" या "{4} को Short और T-shirt वाला ड्रॉपडाउन बनाओ"। | {2} ನಲ್ಲಿ ಪ್ರತಿ ನಮೂದಿನ ಹೆಸರು {1}, ಆದ್ದರಿಂದ ಅದು ಉಳಿಯುತ್ತದೆ. ಬದಲಿಸಲು ಹೀಗೆ ಹೇಳಿ: "{3} ಅನ್ನು Product ಎಂದು ಮರುಹೆಸರಿಸಿ" ಅಥವಾ "{4} ಅನ್ನು Short ಮತ್ತು T-shirt ಇರುವ ಡ್ರಾಪ್‌ಡೌನ್ ಮಾಡಿ".
What should we build today? | आज क्या बनाएँ? | ಇಂದು ಏನು ಮಾಡೋಣ?
Built and kept on this phone. No internet needed. | इसी फ़ोन पर बनता और रहता है। इंटरनेट की ज़रूरत नहीं। | ಇದೇ ಫೋನ್‌ನಲ್ಲಿ ತಯಾರಾಗುತ್ತದೆ ಮತ್ತು ಉಳಿಯುತ್ತದೆ. ಇಂಟರ್ನೆಟ್ ಬೇಕಿಲ್ಲ.
Start from an idea | किसी आइडिया से शुरू करें | ಒಂದು ಐಡಿಯಾದಿಂದ ಶುರು ಮಾಡಿ
Hold to delete | मिटाने के लिए दबाकर रखें | ಅಳಿಸಲು ಒತ್ತಿ ಹಿಡಿಯಿರಿ
Works offline, on this phone | बिना इंटरनेट, इसी फ़ोन पर | ಇಂಟರ್ನೆಟ್ ಇಲ್ಲದೆ, ಇದೇ ಫೋನ್‌ನಲ್ಲಿ
Type | लिखें | ಟೈಪ್ ಮಾಡಿ
Scan a page | पन्ना स्कैन करें | ಪುಟ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ
Shop stock & profit | दुकान का स्टॉक और मुनाफ़ा | ಅಂಗಡಿ ಸ್ಟಾಕ್ ಮತ್ತು ಲಾಭ
Tailor orders | सिलाई के ऑर्डर | ಟೈಲರ್ ಆರ್ಡರ್‌ಗಳು
Credit book | उधार खाता | ಸಾಲದ ಪುಸ್ತಕ
Profit & GST calculator | मुनाफ़ा और जीएसटी कैलकुलेटर | ಲಾಭ ಮತ್ತು ಜಿಎಸ್ಟಿ ಕ್ಯಾಲ್ಕುಲೇಟರ್
Tuition fees | ट्यूशन फ़ीस | ಟ್ಯೂಷನ್ ಶುಲ್ಕ
Labour wages | मज़दूरी | ಕೂಲಿ
Milk account | दूध का हिसाब | ಹಾಲಿನ ಲೆಕ್ಕ
Add the first entry | पहली एंट्री जोड़ें | ಮೊದಲ ನಮೂದು ಸೇರಿಸಿ
Choose… | चुनें… | ಆರಿಸಿ…
Type here | यहाँ लिखें | ಇಲ್ಲಿ ಬರೆಯಿರಿ
Tap the mic and say what you keep track of. Your apps show up here. | माइक दबाएँ और बताएँ किसका हिसाब रखते हैं। आपके ऐप यहाँ दिखेंगे। | ಮೈಕ್ ಒತ್ತಿ, ನೀವು ಏನು ಲೆಕ್ಕ ಇಡುತ್ತೀರಿ ಎಂದು ಹೇಳಿ. ನಿಮ್ಮ ಆ್ಯಪ್‌ಗಳು ಇಲ್ಲಿ ಕಾಣುತ್ತವೆ.
Dropdown | ड्रॉपडाउन | ಡ್ರಾಪ್‌ಡೌನ್
Worked out | अपने-आप निकलेगा | ತಾನಾಗಿ ಲೆಕ್ಕ
Type what you want to keep track of… | आप किसका हिसाब रखना चाहते हैं, लिखें… | ಯಾವುದರ ಲೆಕ್ಕ ಇಡಬೇಕು ಎಂದು ಬರೆಯಿರಿ…
Build | बनाएँ | ರಚಿಸಿ
Model | मॉडल | ಮಾಡೆಲ್
Estimate | अनुमान | ಅಂದಾಜು
Fasting | खाली पेट | ಖಾಲಿ ಹೊಟ್ಟೆ
After food | खाने के बाद | ಊಟದ ನಂತರ
Commission | कमीशन | ಕಮಿಷನ್
Matches | मैच | ಪಂದ್ಯಗಳು
Gotra | गोत्र | ಗೋತ್ರ
Wasted | बर्बाद | ವ್ಯರ್ಥ
Delivered | पहुँचाया | ತಲುಪಿಸಲಾಗಿದೆ
Date given | दिया गया दिनांक | ಕೊಟ್ಟ ದಿನಾಂಕ
Deliveries | डिलीवरी | ಡೆಲಿವರಿಗಳು
Production Log | उत्पादन रजिस्टर | ಉತ್ಪಾದನೆ ದಾಖಲೆ
Photo | फ़ोटो | ಫೋಟೋ
Take photo | फ़ोटो खींचें | ಫೋಟೋ ತೆಗೆಯಿರಿ
Gallery | गैलरी | ಗ್ಯಾಲರಿ
Retake | फिर से खींचें | ಮತ್ತೆ ತೆಗೆಯಿರಿ
Choose another | दूसरी चुनें | ಬೇರೆ ಆಯ್ಕೆಮಾಡಿ
Keeping the photo… | फ़ोटो रखी जा रही है… | ಫೋಟೋ ಉಳಿಸಲಾಗುತ್ತಿದೆ…
Photo not found on this phone | यह फ़ोटो इस फ़ोन पर नहीं मिली | ಈ ಫೋಟೋ ಈ ಫೋನ್‌ನಲ್ಲಿ ಸಿಗಲಿಲ್ಲ
Couldn't keep that photo. Try again. | वह फ़ोटो नहीं रख पाए। फिर कोशिश करें। | ಆ ಫೋಟೋ ಉಳಿಸಲಾಗಲಿಲ್ಲ. ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.
No camera app found. Pick a photo from the gallery instead. | कैमरा ऐप नहीं मिला। गैलरी से फ़ोटो चुनें। | ಕ್ಯಾಮೆರಾ ಆ್ಯಪ್ ಸಿಗಲಿಲ್ಲ. ಗ್ಯಾಲರಿಯಿಂದ ಫೋಟೋ ಆಯ್ಕೆಮಾಡಿ.
Allow the camera to take a photo, or pick one from the gallery. | फ़ोटो खींचने के लिए कैमरा की अनुमति दें, या गैलरी से चुनें। | ಫೋಟೋ ತೆಗೆಯಲು ಕ್ಯಾಮೆರಾಗೆ ಅನುಮತಿ ಕೊಡಿ, ಅಥವಾ ಗ್ಯಾಲರಿಯಿಂದ ಆಯ್ಕೆಮಾಡಿ.
Update stock | स्टॉक अपडेट करें | ಸ್ಟಾಕ್ ಅಪ್‌ಡೇಟ್ ಮಾಡಿ
Update stock from a photo | फ़ोटो से स्टॉक अपडेट करें | ಫೋಟೋದಿಂದ ಸ್ಟಾಕ್ ಅಪ್‌ಡೇಟ್ ಮಾಡಿ
Scan a bill or your shelf count. The counts update by themselves. | बिल या अपनी गिनती की पर्ची स्कैन करें। गिनती अपने आप अपडेट हो जाएगी। | ಬಿಲ್ ಅಥವಾ ನಿಮ್ಮ ಎಣಿಕೆಯ ಚೀಟಿ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ. ಎಣಿಕೆ ತಾನಾಗಿ ಅಪ್‌ಡೇಟ್ ಆಗುತ್ತದೆ.
What is on the page? | पन्ने पर क्या है? | ಪುಟದಲ್ಲಿ ಏನಿದೆ?
New goods came | नया माल आया | ಹೊಸ ಸರಕು ಬಂತು
I counted the shelf | मैंने माल गिना | ನಾನು ಸರಕು ಎಣಿಸಿದೆ
These were sold | ये बिक गए | ಇವು ಮಾರಾಟವಾದವು
A supplier's bill. Its quantities are added to {}. | सप्लायर का बिल। इसकी मात्रा {} में जुड़ेगी। | ಸರಬರಾಜುದಾರರ ಬಿಲ್. ಇದರ ಪ್ರಮಾಣ {} ಗೆ ಸೇರುತ್ತದೆ.
Your stock count. What is left becomes exactly the number counted. | आपकी गिनती। बचा हुआ स्टॉक ठीक गिनी हुई संख्या हो जाएगा। | ನಿಮ್ಮ ಎಣಿಕೆ. ಉಳಿದ ಸ್ಟಾಕ್ ಎಣಿಸಿದ ಸಂಖ್ಯೆಯೇ ಆಗುತ್ತದೆ.
A list of what sold. It is added to {}. | बिके माल की सूची। यह {} में जुड़ेगी। | ಮಾರಾಟವಾದವುಗಳ ಪಟ್ಟಿ. ಇದು {} ಗೆ ಸೇರುತ್ತದೆ.
Scan with camera | कैमरे से स्कैन करें | ಕ್ಯಾಮೆರಾದಿಂದ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ
Scan another page | एक और पन्ना स्कैन करें | ಇನ್ನೊಂದು ಪುಟ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ
Type the list | सूची टाइप करें | ಪಟ್ಟಿ ಟೈಪ್ ಮಾಡಿ
Read the list | सूची पढ़ें | ಪಟ್ಟಿ ಓದಿ
Reading the page on this phone… | इसी फ़ोन पर पन्ना पढ़ा जा रहा है… | ಈ ಫೋನ್‌ನಲ್ಲೇ ಪುಟ ಓದಲಾಗುತ್ತಿದೆ…
New item | नया सामान | ಹೊಸ ವಸ್ತು
Not in your list | आपकी सूची में नहीं है | ನಿಮ್ಮ ಪಟ್ಟಿಯಲ್ಲಿ ಇಲ್ಲ
Matched to {} | {} से मिलाया | {} ಗೆ ಹೊಂದಿಸಲಾಗಿದೆ
Qty | मात्रा | ಪ್ರಮಾಣ
Nothing ticked | कुछ भी चुना नहीं | ಏನೂ ಆಯ್ಕೆ ಮಾಡಿಲ್ಲ
Update {} items | {} सामान अपडेट करें | {} ವಸ್ತುಗಳನ್ನು ಅಪ್‌ಡೇಟ್ ಮಾಡಿ
Update 1 item | 1 सामान अपडेट करें | 1 ವಸ್ತು ಅಪ್‌ಡೇಟ್ ಮಾಡಿ
Stock updated: {} items | स्टॉक अपडेट हुआ: {} सामान | ಸ್ಟಾಕ್ ಅಪ್‌ಡೇಟ್ ಆಯಿತು: {} ವಸ್ತುಗಳು
Stock updated: 1 item | स्टॉक अपडेट हुआ: 1 सामान | ಸ್ಟಾಕ್ ಅಪ್‌ಡೇಟ್ ಆಯಿತು: 1 ವಸ್ತು
{} items read · {} in your list · {} new | {1} सामान पढ़े · {2} आपकी सूची में · {3} नए | {1} ವಸ್ತುಗಳು ಓದಲಾಗಿದೆ · {2} ನಿಮ್ಮ ಪಟ್ಟಿಯಲ್ಲಿ · {3} ಹೊಸದು
1 item read · {} in your list · {} new | 1 सामान पढ़ा · {1} आपकी सूची में · {2} नया | 1 ವಸ್ತು ಓದಲಾಗಿದೆ · {1} ನಿಮ್ಮ ಪಟ್ಟಿಯಲ್ಲಿ · {2} ಹೊಸದು
Write one item a line, with how many: Bread 12 | हर लाइन में एक सामान और उसकी गिनती लिखें: Bread 12 | ಪ್ರತಿ ಸಾಲಿನಲ್ಲಿ ಒಂದು ವಸ್ತು ಮತ್ತು ಎಷ್ಟು ಎಂದು ಬರೆಯಿರಿ: Bread 12
No items with numbers found. Hold the bill flat, in good light, with the item names and quantities in the frame. | गिनती वाला कोई सामान नहीं मिला। बिल को सीधा, अच्छी रोशनी में रखें, सामान के नाम और मात्रा फ़्रेम में हों। | ಸಂಖ್ಯೆಯಿರುವ ವಸ್ತು ಸಿಗಲಿಲ್ಲ. ಬಿಲ್ ಅನ್ನು ಚಪ್ಪಟೆಯಾಗಿ, ಒಳ್ಳೆಯ ಬೆಳಕಿನಲ್ಲಿ ಹಿಡಿಯಿರಿ; ವಸ್ತುಗಳ ಹೆಸರು ಮತ್ತು ಪ್ರಮಾಣ ಫ್ರೇಮ್‌ನಲ್ಲಿರಲಿ.
Allow the camera to scan a bill, or pick a photo from the gallery. | बिल स्कैन करने के लिए कैमरे की अनुमति दें, या गैलरी से फ़ोटो चुनें। | ಬಿಲ್ ಸ್ಕ್ಯಾನ್ ಮಾಡಲು ಕ್ಯಾಮೆರಾಗೆ ಅನುಮತಿ ನೀಡಿ, ಅಥವಾ ಗ್ಯಾಲರಿಯಿಂದ ಫೋಟೋ ಆರಿಸಿ.
This app doesn't keep counts of things, so there is no stock to update. | यह ऐप चीज़ों की गिनती नहीं रखता, इसलिए अपडेट करने को कोई स्टॉक नहीं है। | ಈ ಆ್ಯಪ್ ವಸ್ತುಗಳ ಎಣಿಕೆ ಇಡುವುದಿಲ್ಲ, ಹಾಗಾಗಿ ಅಪ್‌ಡೇಟ್ ಮಾಡಲು ಸ್ಟಾಕ್ ಇಲ್ಲ.
Put online | ऑनलाइन डालें | ಆನ್‌ಲೈನ್‌ಗೆ ಹಾಕಿ
A web page anyone can open | एक वेब पेज जिसे कोई भी खोल सके | ಯಾರು ಬೇಕಾದರೂ ತೆರೆಯಬಹುದಾದ ವೆಬ್ ಪುಟ
Send the link or show the QR code. It opens as an https page in any browser, with no app to install. Only what you tick below is on it. | लिंक भेजें या QR कोड दिखाएँ। यह किसी भी ब्राउज़र में https पेज की तरह खुलता है, कोई ऐप इंस्टॉल नहीं करना। उस पर सिर्फ़ वही होगा जो आप नीचे चुनेंगे। | ಲಿಂಕ್ ಕಳುಹಿಸಿ ಅಥವಾ QR ಕೋಡ್ ತೋರಿಸಿ. ಇದು ಯಾವುದೇ ಬ್ರೌಸರ್‌ನಲ್ಲಿ https ಪುಟವಾಗಿ ತೆರೆಯುತ್ತದೆ, ಯಾವ ಆ್ಯಪ್ ಹಾಕಬೇಕಿಲ್ಲ. ನೀವು ಕೆಳಗೆ ಆರಿಸಿದ್ದು ಮಾತ್ರ ಅದರಲ್ಲಿರುತ್ತದೆ.
Show on the page | पेज पर दिखाएँ | ಪುಟದಲ್ಲಿ ತೋರಿಸಿ
Photos stay on this phone | फ़ोटो इसी फ़ोन में रहते हैं | ಫೋಟೋಗಳು ಈ ಫೋನ್‌ನಲ್ಲೇ ಇರುತ್ತವೆ
Customers' numbers. Tick only if they agreed to be shown. | ग्राहकों के नंबर। तभी चुनें जब वे दिखाने के लिए राज़ी हों। | ಗ್ರಾಹಕರ ನಂಬರ್‌ಗಳು. ಅವರು ಒಪ್ಪಿದ್ದರೆ ಮಾತ್ರ ಆರಿಸಿ.
Tick at least one column to make the page. | पेज बनाने के लिए कम से कम एक कॉलम चुनें। | ಪುಟ ಮಾಡಲು ಕನಿಷ್ಠ ಒಂದು ಕಾಲಂ ಆರಿಸಿ.
QR code of the page | पेज का QR कोड | ಪುಟದ QR ಕೋಡ್
Scan with any phone camera to open the page | पेज खोलने के लिए किसी भी फ़ोन के कैमरे से स्कैन करें | ಪುಟ ತೆರೆಯಲು ಯಾವುದೇ ಫೋನ್ ಕ್ಯಾಮೆರಾದಿಂದ ಸ್ಕ್ಯಾನ್ ಮಾಡಿ
Too many entries for a QR code. Share the link instead. | QR कोड के लिए एंट्री बहुत ज़्यादा हैं। लिंक भेजें। | QR ಕೋಡ್‌ಗೆ ನಮೂದುಗಳು ಹೆಚ್ಚಾಗಿವೆ. ಲಿಂಕ್ ಕಳುಹಿಸಿ.
1 entry on the page | पेज पर 1 एंट्री | ಪುಟದಲ್ಲಿ 1 ನಮೂದು
{} entries on the page | पेज पर {} एंट्री | ಪುಟದಲ್ಲಿ {} ನಮೂದುಗಳು
The newest are shown. {} older entries stay on the phone. | सबसे नई एंट्री दिखाई गई हैं। {} पुरानी एंट्री फ़ोन में रहेंगी। | ಹೊಸ ನಮೂದುಗಳನ್ನು ತೋರಿಸಲಾಗಿದೆ. {} ಹಳೆಯ ನಮೂದುಗಳು ಫೋನ್‌ನಲ್ಲೇ ಇರುತ್ತವೆ.
{} older entries are kept on the phone | {} पुरानी एंट्री फ़ोन में रखी हैं | {} ಹಳೆಯ ನಮೂದುಗಳು ಫೋನ್‌ನಲ್ಲಿವೆ
After you add or change entries, share again: the link carries the page as it is now. | एंट्री जोड़ने या बदलने के बाद फिर से भेजें: लिंक में पेज वैसा ही है जैसा अभी है। | ನಮೂದು ಸೇರಿಸಿದ ಅಥವಾ ಬದಲಿಸಿದ ನಂತರ ಮತ್ತೆ ಕಳುಹಿಸಿ: ಲಿಂಕ್‌ನಲ್ಲಿ ಪುಟ ಈಗಿರುವಂತೆಯೇ ಇರುತ್ತದೆ.
Share link | लिंक भेजें | ಲಿಂಕ್ ಕಳುಹಿಸಿ
Copy link | लिंक कॉपी करें | ಲಿಂಕ್ ನಕಲಿಸಿ
Link copied | लिंक कॉपी हो गया | ಲಿಂಕ್ ನಕಲಾಯಿತು
No app to share with. Copy the link instead. | भेजने के लिए कोई ऐप नहीं। लिंक कॉपी करें। | ಕಳುಹಿಸಲು ಯಾವ ಆ್ಯಪ್ ಇಲ್ಲ. ಲಿಂಕ್ ನಕಲಿಸಿ.
No browser on this phone. Share the link instead. | इस फ़ोन में कोई ब्राउज़र नहीं। लिंक भेजें। | ಈ ಫೋನ್‌ನಲ್ಲಿ ಬ್ರೌಸರ್ ಇಲ್ಲ. ಲಿಂಕ್ ಕಳುಹಿಸಿ.
This app has no entries to put on a page. | इस ऐप में पेज पर डालने को कोई एंट्री नहीं है। | ಈ ಆ್ಯಪ್‌ನಲ್ಲಿ ಪುಟಕ್ಕೆ ಹಾಕಲು ನಮೂದುಗಳಿಲ್ಲ.
Made on a phone with Offgrid Studio | Offgrid Studio से फ़ोन पर बनाया गया | Offgrid Studio ಬಳಸಿ ಫೋನ್‌ನಲ್ಲಿ ಮಾಡಲಾಗಿದೆ
Due this month | इस महीने देना है | ಈ ತಿಂಗಳು ಕಟ್ಟಬೇಕು
Reminder every month on the {} | हर महीने {} तारीख को रिमाइंडर | ಪ್ರತಿ ತಿಂಗಳ {} ತಾರೀಖು ರಿಮೈಂಡರ್
1st | 1 | 1ನೇ
2nd | 2 | 2ನೇ
3rd | 3 | 3ನೇ
4th | 4 | 4ನೇ
5th | 5 | 5ನೇ
6th | 6 | 6ನೇ
7th | 7 | 7ನೇ
8th | 8 | 8ನೇ
9th | 9 | 9ನೇ
10th | 10 | 10ನೇ
11th | 11 | 11ನೇ
12th | 12 | 12ನೇ
13th | 13 | 13ನೇ
14th | 14 | 14ನೇ
15th | 15 | 15ನೇ
16th | 16 | 16ನೇ
17th | 17 | 17ನೇ
18th | 18 | 18ನೇ
19th | 19 | 19ನೇ
20th | 20 | 20ನೇ
21st | 21 | 21ನೇ
22nd | 22 | 22ನೇ
23rd | 23 | 23ನೇ
24th | 24 | 24ನೇ
25th | 25 | 25ನೇ
26th | 26 | 26ನೇ
27th | 27 | 27ನೇ
28th | 28 | 28ನೇ
29th | 29 | 29ನೇ
30th | 30 | 30ನೇ
31st | 31 | 31ನೇ
What will you build? | आप क्या बनाएँगे? | ನೀವು ಏನು ಮಾಡುತ್ತೀರಿ?
Tap to speak | बोलने के लिए दबाएँ | ಮಾತನಾಡಲು ಒತ್ತಿ
Ideas | आइडिया | ಐಡಿಯಾಗಳು
Scan page | पेज स्कैन | ಪುಟ ಸ್ಕ್ಯಾನ್
Low stock | स्टॉक कम है | ಸ್ಟಾಕ್ ಕಡಿಮೆ
Low stock: {} left of {} | स्टॉक कम: {2} में {1} बचे | ಸ್ಟಾಕ್ ಕಡಿಮೆ: {2} ನಲ್ಲಿ {1} ಉಳಿದಿದೆ
Warns you when Remaining falls to Reorder at | बचा हुआ स्टॉक "फिर मंगाएँ जब" तक आते ही बताएगा | ಉಳಿದ ಸ್ಟಾಕ್ ಮರು ಆರ್ಡರ್ ಮಟ್ಟಕ್ಕೆ ಬಂದಾಗ ತಿಳಿಸುತ್ತದೆ
Size | साइज़ | ಗಾತ್ರ
Amount given | दी गई रकम | ಕೊಟ್ಟ ಮೊತ್ತ
Amount paid | चुकाई रकम | ಪಾವತಿಸಿದ ಮೊತ್ತ
"""

    /** Words app names are built from: English | हिंदी | ಕನ್ನಡ. Used only when the whole name isn't in a table. */
    private const val WORDS = """
Previous | पिछली | ಹಿಂದಿನ
Current | अभी की | ಈಗಿನ
Morning | सुबह | ಬೆಳಿಗ್ಗೆ
Evening | शाम | ಸಂಜೆ
Litres | लीटर | ಲೀಟರ್
Next | अगली | ಮುಂದಿನ
Owner | मालिक | ಮಾಲೀಕರು
Rate | दर | ದರ
Used | इस्तेमाल | ಬಳಸಿದ
Units | यूनिट | ಯೂನಿಟ್
Joining | जुड़ने की | ಸೇರಿದ
Return | वापसी | ಹಿಂತಿರುಗಿಸುವ
Harvest | कटाई | ಕೊಯ್ಲು
Sowing | बुवाई | ಬಿತ್ತನೆ
Admission | दाखिला | ಪ್ರವೇಶ
House | मकान | ಮನೆ
Receipt | रसीद | ರಸೀದಿ
Doctor | डॉक्टर | ವೈದ್ಯರು
Player | खिलाड़ी | ಆಟಗಾರ
Category | श्रेणी | ವರ್ಗ
Brand | ब्रांड | ಬ್ರಾಂಡ್
Lost Found | खोया-पाया | ಕಳೆದು-ಸಿಕ್ಕಿದ್ದು
Blood Pressure | ब्लड प्रेशर | ರಕ್ತದೊತ್ತಡ
Fish Market | मछली बाज़ार | ಮೀನು ಮಾರುಕಟ್ಟೆ
Auto Rickshaw | ऑटो रिक्शा | ಆಟೋ ರಿಕ್ಷಾ
Bus Pass | बस पास | ಬಸ್ ಪಾಸ್
Hospital | अस्पताल | ಆಸ್ಪತ್ರೆ
Patient | मरीज़ | ರೋಗಿ
Watering | पानी देना | ನೀರುಣಿಸುವಿಕೆ
Loan | लोन | ಸಾಲ
College | कॉलेज | ಕಾಲೇಜು
Fest | फेस्ट | ಫೆಸ್ಟ್
Registration | पंजीकरण | ನೋಂದಣಿ
Mess | मेस | ಮೆಸ್
Rickshaw | रिक्शा | ರಿಕ್ಷಾ
Earnings | कमाई | ಗಳಿಕೆ
Fish | मछली | ಮೀನು
Market | बाज़ार | ಮಾರುಕಟ್ಟೆ
Petrol | पेट्रोल | ಪೆಟ್ರೋಲ್
Expense | खर्च | ಖರ್ಚು
Split | बँटवारा | ಹಂಚಿಕೆ
Planner | योजना | ಯೋಜನೆ
Pass | पास | ಪಾಸ್
Blood | रक्त | ರಕ್ತ
Pressure | दबाव | ಒತ್ತಡ
Push Ups | पुश-अप | ಪುಷ್-ಅಪ್
Sit Ups | सिट-अप | ಸಿಟ್-ಅಪ್
Credit Book | उधार खाता | ಸಾಲದ ಪುಸ್ತಕ
Pet Clinic | पालतू क्लिनिक | ಸಾಕುಪ್ರಾಣಿ ಕ್ಲಿನಿಕ್
Bill Splitter | बिल बँटवारा | ಬಿಲ್ ಹಂಚಿಕೆ
Meter Readings | मीटर रीडिंग | ಮೀಟರ್ ರೀಡಿಂಗ್‌ಗಳು
Meter Reading | मीटर रीडिंग | ಮೀಟರ್ ರೀಡಿಂಗ್
Sweet Shop | मिठाई की दुकान | ಸಿಹಿ ಅಂಗಡಿ
Flower Shop | फूलों की दुकान | ಹೂವಿನ ಅಂಗಡಿ
Clothes Shop | कपड़ों की दुकान | ಬಟ್ಟೆ ಅಂಗಡಿ
Clothing Shop | कपड़ों की दुकान | ಬಟ್ಟೆ ಅಂಗಡಿ
Kirana Shop | किराना दुकान | ಕಿರಾಣಿ ಅಂಗಡಿ
Tea Stall | चाय की दुकान | ಚಹಾ ಅಂಗಡಿ
Vegetable Stall | सब्ज़ी की दुकान | ತರಕಾರಿ ಅಂಗಡಿ
Fruit Stall | फल की दुकान | ಹಣ್ಣಿನ ಅಂಗಡಿ
Milk Delivery | दूध डिलीवरी | ಹಾಲು ವಿತರಣೆ
Shop | दुकान | ಅಂಗಡಿ
Stall | स्टॉल | ಸ್ಟಾಲ್
Store | स्टोर | ಸ್ಟೋರ್
Orders | ऑर्डर | ಆರ್ಡರ್‌ಗಳು
Order | ऑर्डर | ಆರ್ಡರ್
Stock | स्टॉक | ಸ್ಟಾಕ್
Sales | बिक्री | ಮಾರಾಟ
Sale | बिक्री | ಮಾರಾಟ
Purchases | खरीद | ಖರೀದಿ
Expenses | खर्च | ಖರ್ಚು
Payments | भुगतान | ಪಾವತಿಗಳು
Credit | उधार | ಸಾಲ
Book | खाता | ಪುಸ್ತಕ
Books | किताबें | ಪುಸ್ತಕಗಳು
Register | रजिस्टर | ರಿಜಿಸ್ಟರ್
Log | लॉग | ದಾಖಲೆ
Records | रिकॉर्ड | ದಾಖಲೆಗಳು
Tracker | ट्रैकर | ಟ್ರ್ಯಾಕರ್
List | सूची | ಪಟ್ಟಿ
Checklist | चेकलिस्ट | ಪರಿಶೀಲನಾ ಪಟ್ಟಿ
Quiz | क्विज़ | ರಸಪ್ರಶ್ನೆ
Calculator | कैलकुलेटर | ಕ್ಯಾಲ್ಕುಲೇಟರ್
Converter | कन्वर्टर | ಪರಿವರ್ತಕ
Counter | काउंटर | ಎಣಿಕೆ
Timer | टाइमर | ಟೈಮರ್
Stopwatch | स्टॉपवॉच | ಸ್ಟಾಪ್‌ವಾಚ್
Daily | रोज़ की | ದೈನಂದಿನ
Weekly | साप्ताहिक | ವಾರದ
Monthly | मासिक | ಮಾಸಿಕ
Opening | खोलने की | ತೆರೆಯುವ
Closing | बंद करने की | ಮುಚ್ಚುವ
Customer | ग्राहक | ಗ್ರಾಹಕ
Customers | ग्राहक | ಗ್ರಾಹಕರು
Members | सदस्य | ಸದಸ್ಯರು
Patients | मरीज़ | ರೋಗಿಗಳು
Students | छात्र | ವಿದ್ಯಾರ್ಥಿಗಳು
Workers | मज़दूर | ಕಾರ್ಮಿಕರು
Staff | स्टाफ़ | ಸಿಬ್ಬಂದಿ
Tenants | किरायेदार | ಬಾಡಿಗೆದಾರರು
Guests | मेहमान | ಅತಿಥಿಗಳು
Visitors | आगंतुक | ಸಂದರ್ಶಕರು
Classes | कक्षाएँ | ತರಗತಿಗಳು
Class | कक्षा | ತರಗತಿ
Bookings | बुकिंग | ಬುಕಿಂಗ್‌ಗಳು
Appointments | अपॉइंटमेंट | ಅಪಾಯಿಂಟ್‌ಮೆಂಟ್‌ಗಳು
Attendance | हाज़िरी | ಹಾಜರಾತಿ
Fees | फ़ीस | ಶುಲ್ಕ
Fee | फ़ीस | ಶುಲ್ಕ
Rent | किराया | ಬಾಡಿಗೆ
Wages | मज़दूरी | ಕೂಲಿ
Loans | कर्ज़ | ಸಾಲಗಳು
Savings | बचत | ಉಳಿತಾಯ
Budget | बजट | ಬಜೆಟ್
Profit | मुनाफ़ा | ಲಾಭ
Interest | ब्याज | ಬಡ್ಡಿ
Discount | छूट | ರಿಯಾಯಿತಿ
Bill | बिल | ಬಿಲ್
GST | जीएसटी | ಜಿಎಸ್‌ಟಿ
EMI | ईएमआई | ಇಎಂಐ
Temperature | तापमान | ತಾಪಮಾನ
Unit | यूनिट | ಘಟಕ
Gym | जिम | ಜಿಮ್
Clinic | क्लिनिक | ಕ್ಲಿನಿಕ್
Pet | पालतू | ಸಾಕುಪ್ರಾಣಿ
Bakery | बेकरी | ಬೇಕರಿ
Flower | फूल | ಹೂವು
Pottery | मिट्टी के बर्तन | ಕುಂಬಾರಿಕೆ
Vegetable | सब्ज़ी | ತರಕಾರಿ
Vegetables | सब्ज़ियाँ | ತರಕಾರಿಗಳು
Fruit | फल | ಹಣ್ಣು
Sweet | मिठाई | ಸಿಹಿ
Clothes | कपड़े | ಬಟ್ಟೆ
Clothing | कपड़े | ಬಟ್ಟೆ
Kirana | किराना | ಕಿರಾಣಿ
Grocery | किराना | ದಿನಸಿ
Milk | दूध | ಹಾಲು
Dairy | डेयरी | ಡೈರಿ
Tiffin | टिफ़िन | ಟಿಫಿನ್
Tailor | दर्ज़ी | ಟೈಲರ್
Tailoring | सिलाई | ಟೈಲರಿಂಗ್
Salon | सैलून | ಸಲೂನ್
Tuition | ट्यूशन | ಟ್ಯೂಷನ್
Coaching | कोचिंग | ಕೋಚಿಂಗ್
School | स्कूल | ಶಾಲೆ
Library | लाइब्रेरी | ಗ್ರಂಥಾಲಯ
Hostel | हॉस्टल | ಹಾಸ್ಟೆಲ್
Hotel | होटल | ಹೋಟೆಲ್
Farm | खेत | ಹೊಲ
Crop | फ़सल | ಬೆಳೆ
Crops | फ़सलें | ಬೆಳೆಗಳು
Cattle | मवेशी | ಜಾನುವಾರು
Poultry | मुर्गी पालन | ಕೋಳಿ ಸಾಕಣೆ
Medicine | दवा | ಔಷಧ
Medicines | दवाइयाँ | ಔಷಧಗಳು
Pharmacy | दवा की दुकान | ಔಷಧ ಅಂಗಡಿ
Repairs | मरम्मत | ದುರಸ್ತಿ
Repair | मरम्मत | ದುರಸ್ತಿ
Service | सेवा | ಸೇವೆ
Delivery | डिलीवरी | ವಿತರಣೆ
Deliveries | डिलीवरी | ವಿತರಣೆಗಳು
Laundry | लॉन्ड्री | ಲಾಂಡ್ರಿ
Vehicle | गाड़ी | ವಾಹನ
Fuel | ईंधन | ಇಂಧನ
Electricity | बिजली | ವಿದ್ಯುತ್
Water | पानी | ನೀರು
Meter | मीटर | ಮೀಟರ್
Readings | रीडिंग | ರೀಡಿಂಗ್‌ಗಳು
Reading | रीडिंग | ರೀಡಿಂಗ್
Steps | कदम | ಹೆಜ್ಜೆಗಳು
Walk | सैर | ನಡಿಗೆ
Workout | कसरत | ವ್ಯಾಯಾಮ
Fitness | फ़िटनेस | ಫಿಟ್ನೆಸ್
Weight | वज़न | ತೂಕ
Sleep | नींद | ನಿದ್ರೆ
Health | सेहत | ಆರೋಗ್ಯ
Squats | स्क्वाट | ಸ್ಕ್ವಾಟ್
Science | विज्ञान | ವಿಜ್ಞಾನ
Maths | गणित | ಗಣಿತ
Math | गणित | ಗಣಿತ
History | इतिहास | ಇತಿಹಾಸ
English | अंग्रेज़ी | ಇಂಗ್ಲಿಷ್
Exam | परीक्षा | ಪರೀಕ್ಷೆ
Marks | अंक | ಅಂಕಗಳು
Homework | होमवर्क | ಮನೆಗೆಲಸ
Tasks | काम | ಕೆಲಸಗಳು
Habits | आदतें | ಅಭ್ಯಾಸಗಳು
Notes | नोट्स | ಟಿಪ್ಪಣಿಗಳು
Diary | डायरी | ದಿನಚರಿ
Home | घर | ಮನೆ
Family | परिवार | ಕುಟುಂಬ
Party | पार्टी | ಪಾರ್ಟಿ
Wedding | शादी | ಮದುವೆ
Gifts | उपहार | ಉಡುಗೊರೆಗಳು
Event | कार्यक्रम | ಕಾರ್ಯಕ್ರಮ
Inventory | माल सूची | ದಾಸ್ತಾನು
Shopping | खरीदारी | ಶಾಪಿಂಗ್
Cricket | क्रिकेट | ಕ್ರಿಕೆಟ್
Team | टीम | ತಂಡ
Score | स्कोर | ಸ್ಕೋರ್
Scores | स्कोर | ಸ್ಕೋರ್‌ಗಳು
Society | सोसाइटी | ಸೊಸೈಟಿ
Maintenance | रखरखाव | ನಿರ್ವಹಣೆ
Yoga | योग | ಯೋಗ
Dance | नृत्य | ನೃತ್ಯ
Music | संगीत | ಸಂಗೀತ
Cake | केक | ಕೇಕ್
Cakes | केक | ಕೇಕ್‌ಗಳು
Tea | चाय | ಚಹಾ
Juice | जूस | ಜ್ಯೂಸ್
Plants | पौधे | ಗಿಡಗಳು
Garden | बगीचा | ತೋಟ
Car | कार | ಕಾರು
Bike | बाइक | ಬೈಕ್
Auto | ऑटो | ಆಟೋ
Rides | सवारी | ಸವಾರಿಗಳು
Trips | यात्राएँ | ಪ್ರಯಾಣಗಳು
Vaccine | टीका | ಲಸಿಕೆ
Vaccines | टीके | ಲಸಿಕೆಗಳು
Mobile | मोबाइल | ಮೊಬೈಲ್
Phone | फ़ोन | ಫೋನ್
Gold | सोना | ಚಿನ್ನ
Jewellery | गहने | ಆಭರಣ
Chit Fund | चिट फ़ंड | ಚೀಟಿ ಫಂಡ್
Pocket Money | जेब खर्च | ಪಾಕೆಟ್ ಮನಿ
Blood Pressure | ब्लड प्रेशर | ರಕ್ತದೊತ್ತಡ
Blood Sugar | ब्लड शुगर | ರಕ್ತದ ಸಕ್ಕರೆ
& | और | ಮತ್ತು
And | और | ಮತ್ತು
"""
}
