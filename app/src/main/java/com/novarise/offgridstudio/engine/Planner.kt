package com.novarise.offgridstudio.engine

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Reminder
import java.util.Locale

/**
 * Turns a request, spoken or typed in English, Hindi, Kannada or a mix, into an app plan, or a change to one.
 * It only ever fills the plan format; anything the ready-made parts cannot do is declined, not guessed.
 */
object Planner {

    sealed interface Result
    data class Built(val plan: AppPlan, val understood: List<String>) : Result
    data class Changed(val plan: AppPlan, val changes: List<String>) : Result
    /** [picks] are ready requests the person can tap when they haven't said what the app is for. */
    data class Declined(val reason: String, val picks: List<Pair<String, String>> = emptyList()) : Result

    // ---------- text helpers ----------

    /** Folds the two ways of writing nukta letters so spoken and typed Hindi match. */
    fun fold(x: String): String =
        java.text.Normalizer.normalize(Values.normaliseDigits(x), java.text.Normalizer.Form.NFD)
            .replace(NUKTA, "").replace(KN_NUKTA, "").replace("\u200C", "").replace("\u200D", "")

    private const val NUKTA = "\u093C"
    private const val KN_NUKTA = "\u0CBC"
    private const val VIRAMA_KN = '\u0CCD'
    private const val U_SIGN_KN = '\u0CC1'

    private fun isDevanagari(c: Char) = c in '\u0900'..'\u097F'
    private fun isKannada(c: Char) = c in '\u0C80'..'\u0CFF'
    private fun isIndic(c: Char) = isDevanagari(c) || isKannada(c)

    /**
     * Kannada joins endings to the word ("ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ", for orders), so a Kannada key matches the start of a word.
     * A final virama or u-sign changes when an ending is added ("ಹಾಲು", "ಹಾಲಿನ"), so it is left off the key.
     */
    private fun kannadaStem(w: String): String {
        val cut = w.trimEnd(VIRAMA_KN, U_SIGN_KN)
        return if (cut.length >= 3) cut else w
    }

    /** Case endings taken off a Kannada word before it names anything: "ಅಂಗಡಿಗೆ" → "ಅಂಗಡಿ". */
    private val kannadaEndings = listOf("ಗಳಿಗಾಗಿ", "ಗಳಿಗೆ", "ಗಳನ್ನು", "ಕ್ಕಾಗಿ", "ಗಾಗಿ", "ಕ್ಕೆ", "ಗಳ", "ಗೆ", "ದ").map { fold(it) }

    private fun withoutEnding(w: String): String {
        if (w.none { isKannada(it) }) return w
        kannadaEndings.forEach { e -> if (w.endsWith(e) && w.length - e.length >= 2) return w.dropLast(e.length) }
        return w
    }

    fun normalise(text: String): String = normalise(text, false)

    /** With [commas], a comma, colon or bracket stays as a word of its own: it is where one choice or column ends. */
    fun normalise(text: String, commas: Boolean): String {
        // an example copied with its note ("… → Units and Bill are worked out automatically"): the note is not the request
        var s = fold(text.split(Regex("\\s*(?:→|⇒|->|=>)")).first().lowercase(Locale.ROOT))
        // "is worked out automatically" says how, it is not a column
        s = s.replace(Regex("\\b(?:is|are|will be|gets?|should be|to be)\\s+(?:worked out|calculated|computed|auto ?calculated|automatic)(?:\\s+(?:automatically|by itself|itself|for me))?\\b"), " ")
        // "7.5 rupees": a decimal point between digits is part of the number
        s = s.replace(Regex("(\\d)\\.(\\d)"), "$1\u2024$2")
        if (commas) s = s.replace(Regex("[,;:()/]"), " , ")
        s = s.replace(Regex("[\"\u201C\u201D'\u2018\u2019?!.,;:()]").let { if (commas) Regex("[\"\u201C\u201D'\u2018\u2019?!.;:()]") else it }, " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        // words the phone's recogniser mishears in these requests
        misheard.forEach { (rx, to) -> s = rx.replace(s, to) }
        s = s.replace('\u2024', '.')
        // "tickbox", "tick-box", "check box", "tik box": all one tick box
        s = s.replace(Regex("\\b(?:tick|tik|tic|check)[ -]?box(?:es)?\\b"), "tick box")
        return s
    }

    private val misheard = listOf(
        Regex("\\bprophets\\b") to "profits", Regex("\\bprophet\\b") to "profit", Regex("\\bprofit able\\b") to "profitable",
        Regex("\\bper ?cent(age)?\\b") to "percent", Regex("\\bpercentage\\b") to "percent", Regex("\\bper sent\\b") to "percent",
        Regex("\\bt[ -]?shirts?\\b") to "t-shirts",
        // "meals per day, price per meal" heard over a noisy line
        Regex("\\b(?:mules|meels|mills) per\\b") to "meals per", Regex("\\b(?:reeding|redding|reding)s?\\b") to "reading", Regex("\\b(?:tiff in|tiff and|tiffany|tiffen|tifin)\\b") to "tiffin", Regex("\\bunit s\\b") to "units", Regex("\\b(?:meet her|meeter|metre) reading") to "meter reading", Regex("\\b(?:old|opening|last|last month|starting|start|initial|earlier|before) (?:meter )?reading") to "previous reading", Regex("\\b(?:new|closing|present|this month|end|ending|final|latest|today) (?:meter )?reading") to "current reading", Regex("\\bunits (?:consumed|used up|spent)\\b") to "units used", Regex("\\b(?:christ|prize|prise|rice|pries) per (meal|unit|day|kg|piece|item|plate|can)\\b") to "price per $1",
        // "item name" is often heard as "its name"; "change its name" is still the app's name
        Regex("(?<!change |rename |set |edit |update |what is |whats )\\b(?:it s|its|it is) name\\b") to "item name",
        // GST said letter by letter, as a recogniser writes it: "g s t", "g s d", "जी एस टी", "ಜಿ ಎಸ್ ಟಿ"
        Regex("\\b(?:g ?s ?[tdp]|g s ?t|j ?s ?t|g\\.s\\.t\\.?)\\b") to "gst",
        Regex(fold("जी\\s?एस\\s?टी")) to fold("जीएसटी"), Regex(fold("ಜಿ\\s?ಎಸ್\\s?ಟಿ")) to fold("ಜಿಎಸ್ಟಿ"),
        Regex("\\bcollum\\b|\\bcolum\\b|\\bcolumn's\\b") to "column", Regex("\\bsold out\\b") to "sold",
        Regex("\\bprofit and lost\\b") to "profit and loss", Regex("\\b(cost|selling|sale|sell) prize\\b") to "$1 price",
        Regex("\\b(cell|sailing|seling) price\\b") to "selling price", Regex("\\bstalks?\\b") to "stock",
        Regex("\\btaylors?\\b") to "tailor", Regex("\\btution\\b") to "tuition", Regex("\\binventry\\b") to "inventory",
        Regex("\\bremaning\\b") to "remaining", Regex("\\bexpanses\\b") to "expenses", Regex("\\bcurtas?\\b") to "kurtas",
        // Hindi typed in English letters, a whole request: "mere dukaan ke liye ek app banao jisme item, kitna bika aur munafa ho"
        Regex("\\b(?:rakhne|rakhna|likhne|likhna|track karne|note karne|maintain karne) (?=ka |ki |ke )") to "",
        Regex("^(?:mujhe |hame |humein |mere ko )?(?:ek |koi )?(?:app|application) (?:chahiye|banao|bana do|banado|banaiye|bana dijiye|bnao|bana de)(?: (?:jisme|jismein|jis mein|usme))?\\b") to "make an app with",
        Regex("^(?:mujhe |hame |humein |mere ko )?(.+?) (?:ke liye|ke lie|keliye|ka|ki|ke) (?:ek |koi )?(?:app|application|aap|ap) (?:banao|bana do|banado|banaiye|bana dijiye|banana hai|chahiye|bnao|bana de)\\b(?: (?:jisme|jismein|jisme ki|jis mein|jisme mujhe|jahan|jaha|aur usme|usme|usmein))?(.*)$") to "make an app for $1 with $2",
        Regex("\\b(?:jisme|jismein|jis mein)\\b") to "with",
        Regex("\\b(?:mera|meri|mere|hamara|hamari|hamare|apna|apni|apne)\\b") to "my",
        Regex("\\b(?:yaad (?:dilao|dila do|dilana|dilaana|karao|kara do|dilaiye)|reminder (?:do|dena|bhejo|lagao))\\b") to "remind me",
        Regex("\\b(?:fingerprint|finger print|taala|tala) (?:lagao|laga do|se band karo|lock karo)\\b") to "lock with fingerprint",
        Regex("\\b(?:kitna|kitne|kitni) (?:bika|bike|biki|becha|beche|bechi)\\b|\\b(?:bika|bike|biki) hua\\b|\\bbika\\b") to "sold",
        Regex("\\b(?:kitna|kitne|kitni) (?:bacha|bache|bachi)(?: hua| hue)?\\b|\\bbacha hua\\b|\\bbache hue\\b") to "remaining",
        Regex("\\b(?:kitna|kitne|kitni) (?:aaya|aaye|aya|kharida|kharide|banaya|banaye|bana)\\b") to "stock",
        Regex("\\b(?:kitna|kitne|kitni) (?:kharab|bekar|waste) (?:hua|hue|huye)\\b|\\bkharab hua\\b") to "wasted",
        Regex("\\b(?:khareed|kharid|kharidi) (?:ka |ki )?(?:daam|dam|keemat|kimat|rate)\\b") to "cost price",
        Regex("\\b(?:bechne|bikri|bechne wala) (?:ka |ki )?(?:daam|dam|keemat|kimat|rate)\\b") to "selling price",
        Regex("\\b(?:daam|dam|keemat|kimat|keemath)\\b") to "price",
        Regex("\\b([a-z]+) (?:ka|ki|ke) (?:naam|nam)\\b(?! (?:badal|badlo|badle|badla|change|rakho|rakh do|karo))") to "$1 name",
        Regex("\\b(?:naam|nam)\\b(?! (?:badal|badlo|badle|badla|change|rakho|rakh do|karo))") to "name",
        Regex("\\b(?:grahak|graahak|customer ka)\\b") to "customer", Regex("\\b(?:vidyarthi|chhatra|chatra|bachche|bacche)\\b") to "student",
        Regex("\\b(?:kaksha|kaksh)\\b") to "class", Regex("\\b(?:darzi|darji)\\b") to "tailor", Regex("\\b(?:naap)\\b") to "measurements",
        Regex("\\b(?:dawai|dawa|dawaai)\\b") to "medicine", Regex("\\b(?:tankhwah|tankha|tankhwa|vetan|pagaar|pagar)\\b") to "salary",
        Regex("\\b(?:hazri|haziri|haajri|upasthiti)\\b") to "attendance", Regex("\\b(?:kiraya|kiraaya)\\b") to "rent", Regex("\\b(?:doodh|dudh)\\b") to "milk",
        Regex("\\b(?:karigar|kaarigar|mazdoor|majdoor|naukar)\\b") to "worker",
        Regex("\\b(?:maatra|matra|ginti)\\b") to "quantity", Regex("\\b(?:kamai|kamaai|aamdani)\\b") to "income",
        Regex("\\b(?:har|hr) (?:mahine|mahina|maheene|mahinay|month)\\b") to "every month",
        Regex("\\b(?:ki |ko )?(\\d{1,2}) (?:tarikh|tareekh|taarikh|tarik)(?: ko| tak)?\\b") to "on the $1th",
        // the day said before "remind me": "every month on the 5th remind me" reads as "remind me every month on the 5th"
        Regex("\\b((?:every|each) month on the \\d{1,2}(?:st|nd|rd|th)|on the \\d{1,2}(?:st|nd|rd|th) of (?:every|each) month) (remind me|reminder|send reminder)\\b") to "$2 $1",
        Regex("(?<![0-9] )\\b(?:tarikh|tareekh|taarikh)\\b") to "date", Regex("\\b(?:roz|rozana|roj|rojana)\\b") to "daily",
        Regex("\\b(?:diya|diye|jama)\\b") to "paid", Regex("\\b(?:samaan|saaman|saman)\\b") to "items",
        Regex("\\s(?:ho|hon|hai|hain|chahiye|rakho|rahe|ho jaye)$") to "",
        // Hindi typed in English letters: "profit percent hatao aur expenses ke hisaab se profit percent jodo"
        Regex("\\b(add|remove|delete|rename|replace) (?:karo|kar do|kardo|kar dijiye|kijiye|karen|karna)\\b") to "$1",
        Regex("\\b(?:hatao|hata do|hatado|hata dijiye|hataiye|hatayen|nikalo|nikal do|nikaal do|mitao)\\b") to "remove",
        Regex("\\b(?:jodo|jod do|jodd do|jodiye|jod dijiye|joro|dalo|daalo|daal do|lagao|laga do)\\b") to "add",
        Regex("\\b(?:aur|or phir|phir)\\b") to "and",
        Regex("\\b(?:ka|ki|ke) (?:naya |nayi |naye |ek )?(column|field|kolam|colum)\\b") to "$1", Regex("\\b(?:naya|nayi|naye) (column|field)\\b") to "$1",
        Regex("\\bkolam\\b") to "column",
        Regex("\\b(?:munafa|munaafa|munafaa|munaffa)\\b") to "profit", Regex("\\b(?:nuksan|nuksaan|nukshan|ghata)\\b") to "loss",
        Regex("\\b(?:bikri|bikree|bikry)\\b") to "sales", Regex("\\b(?:kapde|kapda|kapdon|kapre)\\b") to "clothes",
        Regex("\\b(?:dukaan|dukan|dukaan|dukhan)\\b") to "shop", Regex("\\b(?:kharcha|kharche|kharch|karcha)\\b") to "expenses",
        Regex("\\b(?:baaki|baki|bakaya)\\b") to "balance", Regex("\\b(?:paisa|paise|rakam)\\b") to "amount",
        Regex("\\b(?:hisaab|hisab|hisaap) ?(?:kitaab|kitab)\\b") to "hisaab", Regex(fold("हिसाब[- ]?किताब")) to fold("हिसाब"),
        Regex(fold("ಲೆಕ್ಕ[- ]?ಪತ್ರ")) to fold("ಲೆಕ್ಕ"),
        Regex("\\b([a-z]+) (?:ka|ki|ke) (?:hisaab|hisab|hisaap)\\b(?! se)") to "$1 accounts",
    )

    private fun has(s: String, vararg words: String): Boolean = words.any { raw ->
        val w = fold(raw)
        if (w.any { ch -> isKannada(ch) }) Regex("(^|\\s)" + Regex.escape(kannadaStem(w))).containsMatchIn(s)
        else if (w.any { ch -> isDevanagari(ch) }) s.contains(w)
        else Regex("(^|[^a-z])" + Regex.escape(w) + "([^a-z]|$)").containsMatchIn(s)
    }

    // ---------- fields ----------

    /** [kind] is the template box it stands for (Rate for Price); [spoken] keeps the person's own word as the name ("Salary", "Batch timing"). */
    private data class FieldWord(val words: List<String>, val name: String, val type: FieldType, val kind: String = name, val spoken: Boolean = false)

    private val kannadaFieldWords = mapOf(
        "Phone" to listOf("ಫೋನ್ ನಂಬರ್", "ಮೊಬೈಲ್ ನಂಬರ್", "ಫೋನ್", "ಮೊಬೈಲ್"),
        "Address" to listOf("ವಿಳಾಸ"),
        "Measurements" to listOf("ಅಳತೆ"),
        "Advance" to listOf("ಮುಂಗಡ", "ಅಡ್ವಾನ್ಸ್"),
        "Balance" to listOf("ಬಾಕಿ"),
        "Fee" to listOf("ಶುಲ್ಕ", "ಫೀಸ್"),
        "Rent" to listOf("ಬಾಡಿಗೆ"),
        "Price" to listOf("ಬೆಲೆ"),
        "Amount" to listOf("ಮೊತ್ತ", "ರೂಪಾಯಿ"),
        "Due" to listOf("ಕೊನೆಯ ದಿನಾಂಕ", "ಡೆಲಿವರಿ"),
        "Date" to listOf("ದಿನಾಂಕ", "ತಾರೀಖು"),
        "Quantity" to listOf("ಪ್ರಮಾಣ", "ಲೀಟರ್", "ಕೆಜಿ"),
        "Paid" to listOf("ಪಾವತಿಸಿದ", "ಪಾವತಿ"),
        "Item" to listOf("ವಸ್ತು", "ಬಟ್ಟೆ", "ಐಟಂ"),
        "Problem" to listOf("ಸಮಸ್ಯೆ"),
        "Class" to listOf("ತರಗತಿ"),
        "Room" to listOf("ಕೊಠಡಿ"),
        "Notes" to listOf("ಟಿಪ್ಪಣಿ"),
        "Name" to listOf("ಹೆಸರು"),
    )

    private val fieldWords get() = fieldWordsAll
    private val fieldWordsAll by lazy { baseFieldWords.map { it.copy(words = it.words + kannadaFieldWords[it.name].orEmpty()) } }

    private val baseFieldWords = listOf(
        // Specific phrases first, so "fees paid by" isn't taken for Fee and "late fee" isn't the fee itself.
        FieldWord(listOf("paid by", "who paid", "payer", "paid from", "किसने दिया", "किसने दी", "किसने भरा", "किसने भरी", "किसने", "ಯಾರು ಪಾವತಿಸಿದರು", "ಯಾರು ಕೊಟ್ಟರು", "ಯಾರು"), "Paid by", FieldType.TEXT),
        FieldWord(listOf("paid on", "payment date", "date paid", "paid date", "date of payment", "भुगतान की तारीख", "ಪಾವತಿ ದಿನಾಂಕ"), "Paid on", FieldType.DATE),
        FieldWord(listOf("payment mode", "payment method", "mode of payment", "payment type", "cash or upi", "upi or cash", "cash upi", "भुगतान का तरीका", "ಪಾವತಿ ವಿಧಾನ"), "Payment mode", FieldType.TEXT),
        FieldWord(listOf("late fine", "late fee", "late fees", "fine", "penalty", "जुर्माना", "ದಂಡ"), "Late fine", FieldType.MONEY),
        FieldWord(listOf("discount", "छूट", "ರಿಯಾಯಿತಿ"), "Discount", FieldType.MONEY),
        FieldWord(listOf("receipt number", "receipt no", "receipt", "bill number", "bill no", "invoice number", "invoice no", "रसीद", "ರಸೀದಿ"), "Receipt no", FieldType.TEXT, spoken = true),
        FieldWord(listOf("email", "e-mail", "email id", "mail id", "ईमेल", "ಇಮೇಲ್"), "Email", FieldType.TEXT),
        FieldWord(listOf("section", "सेक्शन", "ವಿಭಾಗ"), "Section", FieldType.TEXT),
        FieldWord(listOf("roll number", "roll no", "रोल नंबर", "ರೋಲ್ ನಂಬರ್"), "Roll no", FieldType.TEXT),
        FieldWord(listOf("days worked", "working days", "days present", "no of days", "number of days", "days", "दिन काम", "ಕೆಲಸದ ದಿನ"), "Days worked", FieldType.NUMBER),
        FieldWord(listOf("daily wage", "wage per day", "per day wage", "daily rate", "रोज की मजदूरी", "दिहाड़ी"), "Daily wage", FieldType.MONEY),
        FieldWord(listOf("flavour", "flavor", "flavours", "flavors", "फ्लेवर", "ಫ್ಲೇವರ್"), "Flavour", FieldType.TEXT),
        FieldWord(listOf("rsvp", "coming or not", "attending"), "Coming", FieldType.CHECK),
        FieldWord(listOf("total", "total amount", "grand total", "कुल", "टोटल", "ಒಟ್ಟು"), "Total", FieldType.MONEY),
        FieldWord(listOf("phone number", "mobile number", "phone", "mobile", "contact", "फोन नंबर", "मोबाइल नंबर", "फोन", "मोबाइल"), "Phone", FieldType.PHONE),
        FieldWord(listOf("address", "पता"), "Address", FieldType.TEXT),
        FieldWord(listOf("size", "sizes"), "Size", FieldType.TEXT, kind = "Measurements"),
        FieldWord(listOf("measurements", "measurement", "नाप", "माप"), "Measurements", FieldType.TEXT),
        FieldWord(listOf("advance", "एडवांस", "अग्रिम"), "Advance", FieldType.MONEY),
        FieldWord(listOf("balance", "due amount", "pending amount", "बाकी", "बकाया"), "Balance", FieldType.MONEY),
        FieldWord(listOf("fees", "fee", "फीस"), "Fee", FieldType.MONEY),
        FieldWord(listOf("rent", "किराया"), "Rent", FieldType.MONEY),
        FieldWord(listOf("interest rate", "rate of interest", "interest percent", "interest %", "ब्याज दर", "ब्याज"), "Interest rate", FieldType.NUMBER),
        FieldWord(listOf("rate", "rates", "रेट"), "Rate", FieldType.MONEY, kind = "Price"),
        FieldWord(listOf("price", "cost", "कीमत", "दाम", "kimat", "keemat", "daam"), "Price", FieldType.MONEY),
        FieldWord(listOf("charge", "charges", "चार्ज"), "Charge", FieldType.MONEY),
        FieldWord(listOf("amount", "money", "rupees", "रकम", "राशि", "पैसे", "पैसा", "udhaar", "udhar", "udhari", "owe", "owes", "owed"), "Amount", FieldType.MONEY),
        FieldWord(listOf("birthday", "birthdays", "date of birth", "dob", "जन्मदिन", "ಹುಟ್ಟುಹಬ್ಬ"), "Birthday", FieldType.DATE),
        FieldWord(listOf("low stock alert", "low stock", "reorder level", "reorder", "minimum stock"), "Reorder at", FieldType.NUMBER),
        FieldWord(listOf("due date", "delivery date", "due", "deadline", "ready by", "डिलीवरी की तारीख", "डिलीवरी"), "Due", FieldType.DATE),
        FieldWord(listOf("expiry date", "expiry", "expires", "exp date", "best before"), "Expiry", FieldType.DATE),
        FieldWord(listOf("date", "dates", "तारीख", "तिथि", "दिन", "tarikh", "tareekh"), "Date", FieldType.DATE),
        FieldWord(listOf("sold", "बिका", "बिके", "ಮಾರಾಟವಾದ"), "Sold", FieldType.NUMBER),
        FieldWord(listOf("remaining", "बचा", "बचे", "ಉಳಿದ"), "Remaining", FieldType.NUMBER),
        FieldWord(listOf("quantity", "qty", "litres", "liters", "litre", "kg", "count", "मात्रा", "लीटर", "किलो"), "Quantity", FieldType.NUMBER),
        FieldWord(listOf("status", "स्थिति", "स्टेटस", "ಸ್ಥಿತಿ"), "Status", FieldType.TEXT),
        FieldWord(listOf("done"), "Done", FieldType.CHECK),
        FieldWord(listOf("paid", "जमा", "भुगतान"), "Paid", FieldType.CHECK),
        FieldWord(listOf("delivered", "डिलीवर"), "Delivered", FieldType.CHECK),
        FieldWord(listOf("sets", "ಸೆಟ್"), "Sets", FieldType.NUMBER),
        FieldWord(listOf("reps", "repetitions"), "Reps", FieldType.NUMBER),
        FieldWord(listOf("weight", "वजन", "वज़न", "ತೂಕ"), "Weight", FieldType.NUMBER),
        FieldWord(listOf("marks", "mark", "अंक", "ಅಂಕ"), "Marks", FieldType.NUMBER),
        FieldWord(listOf("rating", "ratings", "stars", "रेटिंग", "ರೇಟಿಂಗ್"), "Rating", FieldType.NUMBER),
        FieldWord(listOf("hours", "घंटे", "ಗಂಟೆ"), "Hours", FieldType.NUMBER),
        FieldWord(listOf("goals", "गोल", "ಗೋಲ್"), "Goals", FieldType.NUMBER),
        FieldWord(listOf("age", "उम्र", "ವಯಸ್ಸು"), "Age", FieldType.NUMBER),
        FieldWord(listOf("subject", "subjects", "विषय", "ವಿಷಯ"), "Subject", FieldType.TEXT),
        FieldWord(listOf("company", "कंपनी", "ಕಂಪನಿ"), "Company", FieldType.TEXT),
        FieldWord(listOf("blood group", "ब्लड ग्रुप", "रक्त समूह", "ರಕ್ತದ ಗುಂಪು"), "Blood group", FieldType.TEXT),
        FieldWord(listOf("place", "places", "location", "जगह", "स्थान", "ಸ್ಥಳ"), "Place", FieldType.TEXT),
        FieldWord(listOf("priority", "प्राथमिकता", "ಆದ್ಯತೆ"), "Priority", FieldType.TEXT),
        // everyday columns people name in their lists
        FieldWord(listOf("mrp", "m r p", "maximum retail price"), "MRP", FieldType.MONEY),
        FieldWord(listOf("out of", "max marks", "maximum marks", "total marks"), "Out of", FieldType.NUMBER),
        FieldWord(listOf("salary", "salaries", "wage", "wages", "monthly salary", "वेतन", "तनख्वाह", "ಸಂಬಳ"), "Wage", FieldType.MONEY, spoken = true),
        FieldWord(listOf("fare", "fares", "किराया भाड़ा"), "Fare", FieldType.MONEY, kind = "Amount"),
        FieldWord(listOf("bill amount", "bill"), "Bill", FieldType.MONEY, kind = "Amount"),
        FieldWord(listOf("security deposit", "deposit", "deposits"), "Deposit", FieldType.MONEY),
        FieldWord(listOf("premium"), "Premium", FieldType.MONEY),
        FieldWord(listOf("photo", "photos", "picture", "pictures", "pic", "pics", "image", "images", "selfie", "snap", "फोटो", "तस्वीर", "चित्र", "ಫೋಟೋ", "ಚಿತ್ರ"), "Photo", FieldType.PHOTO),
        FieldWord(listOf("model", "model name"), "Model", FieldType.TEXT, kind = "Device", spoken = true),
        FieldWord(listOf("estimate", "estimated cost", "quote"), "Estimate", FieldType.MONEY, kind = "Charge", spoken = true),
        FieldWord(listOf("fasting", "fasting sugar"), "Fasting", FieldType.NUMBER),
        FieldWord(listOf("after food", "post meal", "after meal", "pp"), "After food", FieldType.NUMBER),
        FieldWord(listOf("commission"), "Commission", FieldType.MONEY),
        FieldWord(listOf("matches", "matches played"), "Matches", FieldType.NUMBER),
        FieldWord(listOf("gotra", "nakshatra", "rashi"), "Gotra", FieldType.TEXT, spoken = true),
        FieldWord(listOf("made", "produced", "prepared", "baked", "cooked"), "Made", FieldType.NUMBER),
        FieldWord(listOf("wasted", "waste", "wastage", "damaged"), "Wasted", FieldType.NUMBER),
        FieldWord(listOf("odometer", "odometer reading", "km reading", "meter reading"), "Odometer", FieldType.NUMBER),
        FieldWord(listOf("kilometres", "kilometers", "kilometre", "kilometer", "km", "kms", "distance"), "Kilometres", FieldType.NUMBER),
        FieldWord(listOf("no of guests", "number of guests", "number of people", "no of people", "kitne log", "guests", "persons", "pax", "head count", "headcount"), "Guests", FieldType.NUMBER),
        FieldWord(listOf("no of orders", "number of orders", "orders delivered", "orders", "deliveries", "parcels"), "Orders", FieldType.NUMBER),
        FieldWord(listOf("no of pages", "number of pages", "pages"), "Pages", FieldType.NUMBER),
        FieldWord(listOf("copies"), "Copies", FieldType.NUMBER),
        FieldWord(listOf("units"), "Units", FieldType.NUMBER),
        FieldWord(listOf("calories", "kcal"), "Calories", FieldType.NUMBER),
        FieldWord(listOf("acres", "acre"), "Acres", FieldType.NUMBER),
        FieldWord(listOf("fat", "fat percent", "fat %", "snf"), "Fat", FieldType.NUMBER),
        FieldWord(listOf("yield", "produce"), "Yield", FieldType.NUMBER),
        FieldWord(listOf("glasses"), "Glasses", FieldType.NUMBER),
        FieldWord(listOf("plates"), "Plates", FieldType.NUMBER),
        FieldWord(listOf("cans"), "Cans", FieldType.NUMBER),
        FieldWord(listOf("runs"), "Runs", FieldType.NUMBER),
        FieldWord(listOf("wickets"), "Wickets", FieldType.NUMBER),
        FieldWord(listOf("meals"), "Meals", FieldType.NUMBER),
        FieldWord(listOf("waist"), "Waist", FieldType.NUMBER),
        FieldWord(listOf("chest"), "Chest", FieldType.NUMBER),
        FieldWord(listOf("hip", "hips"), "Hip", FieldType.NUMBER),
        FieldWord(listOf("height"), "Height", FieldType.NUMBER),
        FieldWord(listOf("returned", "given back"), "Returned", FieldType.CHECK),
        FieldWord(listOf("payment status", "paid status"), "Paid", FieldType.CHECK),
        FieldWord(listOf("time", "timing", "समय", "ಸಮಯ"), "Time", FieldType.TEXT),
        FieldWord(listOf("month", "months", "mahina", "महीना"), "Month", FieldType.TEXT),
        FieldWord(listOf("batch timing", "batch time", "batch timings", "batch"), "Batch", FieldType.TEXT, spoken = true),
        FieldWord(listOf("plan", "plans", "package", "packages", "membership type"), "Plan", FieldType.TEXT, spoken = true),
        FieldWord(listOf("category", "categories"), "Category", FieldType.TEXT),
        FieldWord(listOf("role"), "Role", FieldType.TEXT),
        FieldWord(listOf("meal", "meal type"), "Meal", FieldType.TEXT),
        FieldWord(listOf("instrument"), "Instrument", FieldType.TEXT),
        FieldWord(listOf("doctor", "doctors"), "Doctor", FieldType.TEXT),
        FieldWord(listOf("service", "services"), "Service", FieldType.TEXT),
        FieldWord(listOf("gender", "sex"), "Gender", FieldType.TEXT),
        FieldWord(listOf("colour", "color", "colours", "colors"), "Colour", FieldType.TEXT),
        FieldWord(listOf("genre"), "Genre", FieldType.TEXT),
        FieldWord(listOf("brand"), "Brand", FieldType.TEXT),
        FieldWord(listOf("title"), "Title", FieldType.TEXT),
        FieldWord(listOf("author"), "Author", FieldType.TEXT),
        FieldWord(listOf("breed"), "Breed", FieldType.TEXT),
        FieldWord(listOf("venue", "hall"), "Venue", FieldType.TEXT),
        FieldWord(listOf("captain"), "Captain", FieldType.TEXT),
        FieldWord(listOf("purpose", "reason"), "Purpose", FieldType.TEXT),
        FieldWord(listOf("topic"), "Topic", FieldType.TEXT),
        FieldWord(listOf("result"), "Result", FieldType.TEXT),
        FieldWord(listOf("menu"), "Menu", FieldType.TEXT),
        FieldWord(listOf("food"), "Food", FieldType.TEXT),
        FieldWord(listOf("gift", "gifts"), "Gift", FieldType.TEXT),
        FieldWord(listOf("event", "occasion"), "Event", FieldType.TEXT),
        FieldWord(listOf("task"), "Task", FieldType.TEXT),
        FieldWord(listOf("bank"), "Bank", FieldType.TEXT),
        FieldWord(listOf("supplier", "suppliers", "vendor"), "Supplier", FieldType.TEXT),
        FieldWord(listOf("ingredients"), "Ingredients", FieldType.TEXT),
        FieldWord(listOf("steps", "method"), "Steps", FieldType.TEXT),
        FieldWord(listOf("product", "products"), "Product", FieldType.TEXT, kind = "Item"),
        FieldWord(listOf("item", "items", "dress", "cloth", "आइटम", "कपड़ा", "कपड़े", "सामान", "saman", "samaan", "maal"), "Item", FieldType.TEXT),
        FieldWord(listOf("device", "model", "डिवाइस"), "Device", FieldType.TEXT),
        FieldWord(listOf("problem", "issue", "complaint", "खराबी", "समस्या"), "Problem", FieldType.TEXT),
        FieldWord(listOf("class", "grade", "standard", "std", "कक्षा", "क्लास"), "Class", FieldType.TEXT),
        FieldWord(listOf("room", "flat", "कमरा"), "Room", FieldType.TEXT),
        FieldWord(listOf("notes", "note", "remarks", "comment", "नोट"), "Notes", FieldType.TEXT),
        FieldWord(listOf("customer name", "name", "customer", "नाम", "ग्राहक", "naam"), "Name", FieldType.TEXT),
    )

    /** Maps a phrase such as "phone number" or "पता" to a field name and type. Unknown words become a text field. */
    fun classifyField(phrase: String): Pair<String, FieldType> {
        val p = normalise(phrase)
        fieldWords.forEach { fw ->
            if (fw.words.any { has(p, it) }) {
                // "cost price", "selling price": which price it is matters
                if (fw.name == "Price") mapOf(fold("खरीद") to "cost", fold("ख़रीद") to "cost", fold("बिक्री") to "selling", fold("बेचने") to "selling",
                    fold("ಖರೀದಿ") to "cost", fold("ಮಾರಾಟ") to "selling").entries.firstOrNull { (w, _) -> has(p, w) }?.let { (_, q) ->
                    return (if (q == "cost") "Cost price" else "Selling price") to fw.type
                }
                if (fw.name == "Price") listOf("cost", "selling", "sale", "buying", "purchase", "wholesale", "retail", "unit", "mrp", "market", "landing")
                    .firstOrNull { has(p, it) }?.let { q ->
                        val Q = q.replaceFirstChar { it.titlecase(Locale.ROOT) }
                        return (if (q == "mrp") "MRP" else if (has(p, "price") || has(p, "rate")) "$Q price" else Q) to fw.type
                    }
                // "parent phone", "customer address": keep whose field it is
                val who = p.split(" ").firstOrNull { it in owners }
                val name = if (who != null) "${who.replaceFirstChar { it.titlecase(Locale.ROOT) }} ${fw.name.lowercase(Locale.ROOT)}" else fw.name
                return name to fw.type
            }
        }
        val words = p.split(" ").filter { it.isNotBlank() && it !in fillerWords }
        val name = words.joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } }
        return name.ifEmpty { "Field" } to FieldType.TEXT
    }

    private val owners = setOf("parent", "father", "mother", "guardian", "customer", "owner", "tenant", "shop", "home", "office", "alternate", "second")

    private val fillerWords = listOf(
        "a", "an", "the", "my", "for", "of", "new", "column", "field", "also", "and", "please", "to", "it", "in", "with",
        "का", "की", "के", "कॉलम", "कालम", "फील्ड", "भी", "एक", "और", "में", "नया", "जोड़ो", "जोड़ें", "जोड़",
        "ಕಾಲಮ್", "ಕಾಲಂ", "ಫೀಲ್ಡ್", "ಸಹ", "ಕೂಡ", "ಒಂದು", "ಮತ್ತು", "ಹೊಸ", "ಸೇರಿಸಿ",
    ).map { fold(it) }.toSet()

    // ---------- templates ----------

    private data class Template(val keys: List<String>, val name: String, val cols: List<Pair<String, FieldType>>, val reminder: Boolean)

    private val T = FieldType.TEXT
    private val M = FieldType.MONEY
    private val N = FieldType.NUMBER
    private val D = FieldType.DATE
    private val P = FieldType.PHONE
    private val C = FieldType.CHECK

    private val kannadaKeys = mapOf(
        "Tailor Orders" to listOf("ಟೈಲರ್", "ಟೈಲರಿಂಗ್", "ದರ್ಜಿ", "ಹೊಲಿಗೆ", "ಬ್ಲೌಸ್"),
        "Milk Deliveries" to listOf("ಹಾಲು", "ಡೈರಿ"),
        "Tuition Fees" to listOf("ಟ್ಯೂಷನ್", "ಕೋಚಿಂಗ್", "ವಿದ್ಯಾರ್ಥಿ"),
        "Repair Jobs" to listOf("ರಿಪೇರಿ", "ದುರಸ್ತಿ", "ಮೆಕ್ಯಾನಿಕ್", "ಗ್ಯಾರೇಜ್"),
        "Service Jobs" to listOf("ಎಲೆಕ್ಟ್ರಿಷಿಯನ್", "ಪ್ಲಂಬರ್", "ಬಡಗಿ"),
        "Credit Book" to listOf("ಸಾಲ", "ಉದ್ರಿ", "ಖಾತೆ", "ಕ್ರೆಡಿಟ್"),
        "Rent Book" to listOf("ಬಾಡಿಗೆ", "ಹಾಸ್ಟೆಲ್"),
        "Stock List" to listOf("ಸ್ಟಾಕ್", "ದಾಸ್ತಾನು", "ಕಿರಾಣಿ", "ಗೋದಾಮು"),
        "Expenses" to listOf("ಖರ್ಚು", "ವೆಚ್ಚ", "ಬಜೆಟ್"),
        "Bills" to listOf("ಬಿಲ್", "ಕಂತು"),
        "Appointments" to listOf("ಬುಕಿಂಗ್", "ಸಲೂನ್", "ಪಾರ್ಲರ್", "ಅಪಾಯಿಂಟ್ಮೆಂಟ್"),
        "Patients" to listOf("ರೋಗಿ", "ಕ್ಲಿನಿಕ್", "ಡಾಕ್ಟರ್", "ವೈದ್ಯ"),
        "Medicines" to listOf("ಔಷಧ", "ಮಾತ್ರೆ", "ಮೆಡಿಕಲ್"),
        "Members" to listOf("ಜಿಮ್", "ಸದಸ್ಯ", "ಯೋಗ"),
        "Attendance" to listOf("ಹಾಜರಾತಿ", "ಹಾಜರಿ"),
        "Staff Wages" to listOf("ಸಂಬಳ", "ಕೂಲಿ", "ವೇತನ", "ಕಾರ್ಮಿಕ", "ನೌಕರ"),
        "Event Bookings" to listOf("ಮದುವೆ", "ಕ್ಯಾಟರಿಂಗ್", "ಕಾರ್ಯಕ್ರಮ", "ಪಾರ್ಟಿ"),
        "Photo Shoots" to listOf("ಫೋಟೋ"),
        "Cake Orders" to listOf("ಕೇಕ್", "ಬೇಕರಿ", "ಸಿಹಿ"),
        "Laundry" to listOf("ಲಾಂಡ್ರಿ", "ಇಸ್ತ್ರಿ", "ಮಡಿವಾಳ"),
        "Tiffin Service" to listOf("ಟಿಫಿನ್", "ಊಟ", "ಮೆಸ್"),
        "Daily Sales" to listOf("ತರಕಾರಿ", "ಹಣ್ಣು", "ಹೂವು"),
        "Farm Book" to listOf("ಕೃಷಿ", "ಬೆಳೆ", "ಗೊಬ್ಬರ", "ಬೀಜ"),
        "Trips" to listOf("ಟ್ಯಾಕ್ಸಿ", "ಆಟೋ", "ಪೆಟ್ರೋಲ್", "ಡೀಸೆಲ್", "ವಾಹನ"),
        "Library" to listOf("ಪುಸ್ತಕ", "ಗ್ರಂಥಾಲಯ", "ಲೈಬ್ರರಿ"),
        "Contacts" to listOf("ಸಂಪರ್ಕ"),
        "Visitors" to listOf("ಸಂದರ್ಶಕ", "ಅತಿಥಿ"),
        "Site Materials" to listOf("ಕಟ್ಟಡ", "ಸಿಮೆಂಟ್", "ಗುತ್ತಿಗೆದಾರ"),
        "Recharges" to listOf("ರೀಚಾರ್ಜ್"),
        "Livestock" to listOf("ಹಸು", "ಎಮ್ಮೆ", "ಕೋಳಿ", "ಮೊಟ್ಟೆ", "ಜಾನುವಾರು"),
        "Purchases" to listOf("ಖರೀದಿ"),
        "Sales" to listOf("ಮಾರಾಟ", "ಆದಾಯ", "ಗಲ್ಲಾ"),
        "Payments" to listOf("ರಸೀದಿ"),
        "Accounts" to listOf("ಲೆಕ್ಕ"),
        "Orders" to listOf("ಆರ್ಡರ್", "ಗ್ರಾಹಕ"),
        "Donations" to listOf("ದೇಣಿಗೆ", "ದೇವಸ್ಥಾನ"),
        "Savings Group" to listOf("ಚೀಟಿ", "ಉಳಿತಾಯ"),
        "Habit Tracker" to listOf("ಅಭ್ಯಾಸ", "ದಿನಚರಿ"),
        "Workout Log" to listOf("ವ್ಯಾಯಾಮ", "ವರ್ಕೌಟ್", "ಜಿಮ್ ವ್ಯಾಯಾಮ"),
        "Weight Log" to listOf("ತೂಕ"),
        "Health Readings" to listOf("ರಕ್ತದೊತ್ತಡ", "ಬಿಪಿ", "ಸಕ್ಕರೆ", "ಶುಗರ್"),
        "Water Intake" to listOf("ನೀರು ಕುಡಿ"),
        "Sleep Log" to listOf("ನಿದ್ದೆ", "ನಿದ್ರೆ"),
        "Diary" to listOf("ಜರ್ನಲ್", "ಟಿಪ್ಪಣಿ ಪುಸ್ತಕ"),
        "Study Planner" to listOf("ಪರೀಕ್ಷೆ", "ಹೋಮ್‌ವರ್ಕ್", "ಮನೆಗೆಲಸ", "ಅಭ್ಯಾಸಕ್ರಮ", "ಓದುವ"),
        "Shopping List" to listOf("ಶಾಪಿಂಗ್", "ಖರೀದಿ ಪಟ್ಟಿ"),
        "Recipes" to listOf("ಅಡುಗೆ", "ರೆಸಿಪಿ"),
        "Birthdays" to listOf("ಹುಟ್ಟುಹಬ್ಬ", "ವಾರ್ಷಿಕೋತ್ಸವ", "ಬರ್ತ್‌ಡೇ"),
        "Watchlist" to listOf("ಸಿನಿಮಾ", "ಚಲನಚಿತ್ರ"),
        "Reading List" to listOf("ಕಾದಂಬರಿ"),
        "Plant Care" to listOf("ಗಿಡ", "ಸಸಿ", "ತೋಟ"),
        "Vaccinations" to listOf("ಲಸಿಕೆ"),
        "Pet Care" to listOf("ನಾಯಿ", "ಬೆಕ್ಕು", "ಸಾಕುಪ್ರಾಣಿ"),
        "Travel Plan" to listOf("ಪ್ರವಾಸ"),
        "Renewals" to listOf("ವಿಮೆ", "ಪಾಲಿಸಿ", "ವಾರಂಟಿ"),
        "Match Scores" to listOf("ಕ್ರಿಕೆಟ್", "ಫುಟ್‌ಬಾಲ್", "ಪಂದ್ಯ", "ಕಬಡ್ಡಿ"),
        "Team Players" to listOf("ಆಟಗಾರ"),
        "Vehicle Log" to listOf("ಬೈಕ್", "ಕಾರು", "ಸ್ಕೂಟರ್"),
        "Job Applications" to listOf("ಉದ್ಯೋಗ", "ಅರ್ಜಿ", "ಸಂದರ್ಶನ"),
        "Leads" to listOf("ವಿಚಾರಣೆ"),
        "Issues" to listOf("ದೂರು"),
        "Investments" to listOf("ಹೂಡಿಕೆ", "ಠೇವಣಿ"),
        "Room Bookings" to listOf("ಹೋಟೆಲ್", "ಲಾಡ್ಜ್"),
        "School Transport" to listOf("ಶಾಲಾ ಬಸ್", "ಬಸ್", "ವ್ಯಾನ್"),
        "Blood Donors" to listOf("ರಕ್ತದಾನ", "ದಾನಿ"),
        "Volunteers" to listOf("ಸ್ವಯಂಸೇವಕ"),
        "Gift Register" to listOf("ಉಡುಗೊರೆ", "ಮುಯ್ಯಿ"),
        "Guest List" to listOf("ಆಹ್ವಾನ"),
        "Menu" to listOf("ಮೆನು"),
        "Price List" to listOf("ದರ ಪಟ್ಟಿ", "ಬೆಲೆ ಪಟ್ಟಿ", "ರೇಟ್ ಲಿಸ್ಟ್"),
        "Catalogue" to listOf("ಕ್ಯಾಟಲಾಗ್", "ಉತ್ಪನ್ನ ಪಟ್ಟಿ"),
        "Timetable" to listOf("ವೇಳಾಪಟ್ಟಿ", "ಟೈಮ್ ಟೇಬಲ್"),
    )

    private val templates by lazy { baseTemplates.map { it.copy(keys = it.keys + kannadaKeys[it.name].orEmpty()) } }

    /** Personal and other everyday trackers: what people keep besides a shop's register. */
    private val everydayTemplates = listOf(
        Template(listOf("habit", "habits", "habit tracker", "routine", "streak", "आदत", "आदतें", "आदत ट्रैकर", "दिनचर्या"),
            "Habit Tracker", listOf("Habit" to T, "Date" to D, "Done" to C, "Notes" to T), false),
        Template(listOf("workout", "workouts", "exercise", "exercises", "gym workout", "running", "walking", "steps", "व्यायाम", "कसरत", "वर्कआउट"),
            "Workout Log", listOf("Exercise" to T, "Sets" to N, "Reps" to N, "Weight" to N, "Date" to D), false),
        Template(listOf("weight", "weight loss", "body weight", "bmi", "वजन", "वज़न"),
            "Weight Log", listOf("Date" to D, "Weight" to N, "Notes" to T), false),
        Template(listOf("blood pressure", "bp", "sugar", "glucose", "readings", "diabetes", "health readings", "ब्लड प्रेशर", "बीपी", "शुगर", "रीडिंग", "डायबिटीज"),
            "Health Readings", listOf("Name" to T, "Date" to D, "BP" to T, "Sugar" to N, "Notes" to T), false),
        Template(listOf("water intake", "drink water", "drinking water", "glasses of water", "पानी पीने", "पानी पीना"),
            "Water Intake", listOf("Date" to D, "Glasses" to N, "Notes" to T), false),
        Template(listOf("sleep", "sleeping", "sleep log", "नींद"),
            "Sleep Log", listOf("Date" to D, "Slept at" to T, "Woke at" to T, "Hours" to N), false),
        Template(listOf("diary", "journal", "mood", "notes app", "notebook", "note book", "डायरी", "जर्नल", "नोट्स", "मूड"),
            "Diary", listOf("Title" to T, "Date" to D, "Note" to T, "Mood" to T), false),
        Template(listOf("study", "studies", "exam", "exams", "homework", "subjects", "syllabus", "revision", "पढ़ाई", "परीक्षा", "होमवर्क", "सिलेबस"),
            "Study Planner", listOf("Subject" to T, "Topic" to T, "Due" to D, "Marks" to N, "Done" to C), true),
        Template(listOf("shopping", "shopping list", "grocery list", "buy list", "things to buy", "खरीदारी", "खरीदारी की लिस्ट", "सामान की लिस्ट"),
            "Shopping List", listOf("Item" to T, "Quantity" to N, "Price" to M, "Bought" to C), false),
        Template(listOf("recipe", "recipes", "cooking", "dishes", "रेसिपी", "व्यंजन", "खाना बनाने"),
            "Recipes", listOf("Dish" to T, "Ingredients" to T, "Steps" to T, "Time (min)" to N), false),
        Template(listOf("birthday", "birthdays", "anniversary", "anniversaries", "जन्मदिन", "बर्थडे", "सालगिरह"),
            "Birthdays", listOf("Name" to T, "Phone" to P, "Birthday" to D, "Notes" to T), true),
        Template(listOf("movie", "movies", "film", "films", "watchlist", "watch list", "series", "web series", "shows", "फिल्म", "फ़िल्म", "फिल्में", "मूवी"),
            "Watchlist", listOf("Title" to T, "Watched" to C, "Rating" to N, "Notes" to T), false),
        Template(listOf("reading list", "books i read", "books i have read", "books read", "novels", "पढ़ी हुई किताबें", "उपन्यास"),
            "Reading List", listOf("Book" to T, "Author" to T, "Finished" to C, "Rating" to N), false),
        Template(listOf("plant", "plants", "garden", "gardening", "watering", "पौध", "बगीचा", "पानी देने"),
            "Plant Care", listOf("Plant" to T, "Watered on" to D, "Notes" to T), true),
        Template(listOf("vaccine", "vaccines", "vaccination", "vaccinations", "immunisation", "immunization", "टीका", "टीके", "टीकाकरण", "वैक्सीन"),
            "Vaccinations", listOf("Name" to T, "Vaccine" to T, "Due" to D, "Given" to C), true),
        Template(listOf("pet", "pets", "dog", "dogs", "cat", "cats", "puppy", "vet", "पालतू", "कुत्ता", "कुत्ते", "बिल्ली"),
            "Pet Care", listOf("Pet" to T, "Care" to T, "Date" to D, "Cost" to M), true),
        Template(listOf("packing list", "packing", "pack list", "things to pack"), "Packing List", listOf("Item" to T, "Packed" to C), false),
        Template(listOf("travel", "travel plan", "trip plan", "itinerary", "holiday", "vacation", "tour", "tours", "यात्रा", "घूमने", "ट्रिप प्लान"),
            "Travel Plan", listOf("Place" to T, "Date" to D, "Stay" to T, "Budget" to M), true),
        Template(listOf("insurance", "policy", "policies", "renewal", "renewals", "warranty", "warranties", "guarantee", "expiry", "licence", "license", "passport", "documents", "बीमा", "पॉलिसी", "वारंटी", "रिन्यूअल"),
            "Renewals", listOf("Item" to T, "Number" to T, "Expires" to D, "Cost" to M), true),
        Template(listOf("cricket", "football", "match", "matches", "score", "scores", "tournament", "kabaddi", "volleyball", "क्रिकेट", "फुटबॉल", "मैच", "स्कोर", "कबड्डी"),
            "Match Scores", listOf("Match" to T, "Date" to D, "Score" to T, "Result" to T), false),
        Template(listOf("players", "player", "team members", "team players", "squad", "खिलाड़ी"),
            "Team Players", listOf("Name" to T, "Phone" to P, "Role" to T, "Notes" to T), false),
        Template(listOf("car service", "bike service", "vehicle service", "service history", "fuel log", "odometer", "my car", "my bike", "scooter", "bike", "car", "बाइक", "स्कूटर", "कार", "गाड़ी की सर्विस"),
            "Vehicle Log", listOf("Service" to T, "Date" to D, "Odometer (km)" to N, "Cost" to M), true),
        Template(listOf("job application", "job applications", "job hunt", "job search", "job applied", "applications", "interview", "interviews", "resume", "नौकरी", "आवेदन", "इंटरव्यू"),
            "Job Applications", listOf("Company" to T, "Role" to T, "Applied on" to D, "Status" to T, "Notes" to T), false),
        Template(listOf("lead", "leads", "follow up", "follow-up", "followup", "prospects", "enquiry", "enquiries", "inquiries", "लीड", "फॉलो अप", "पूछताछ"),
            "Leads", listOf("Name" to T, "Phone" to P, "Interest" to T, "Follow up" to D, "Status" to T), true),
        Template(listOf("bug", "bugs", "issue tracker", "issues", "support tickets", "complaints", "complaint register", "शिकायत", "शिकायतें"),
            "Issues", listOf("Issue" to T, "Priority" to T, "Date" to D, "Status" to T, "Done" to C), false),
        Template(listOf("fixed deposit", "fixed deposits", "fd", "fds", "investment", "investments", "sip", "mutual fund", "mutual funds", "maturity", "एफडी", "निवेश", "म्यूचुअल फंड"),
            "Investments", listOf("Name" to T, "Amount" to M, "Matures on" to D, "Started on" to D), true),
        Template(listOf("hotel", "hotels", "homestay", "lodge", "guest house", "room booking", "room bookings", "check in", "check-in", "होटल", "लॉज", "कमरे की बुकिंग"),
            "Room Bookings", listOf("Guest" to T, "Phone" to P, "Room" to T, "Check-in" to D, "Check-out" to D, "Amount" to M), true),
        Template(listOf("school bus", "school van", "bus", "van", "pickup", "pick up", "स्कूल बस", "वैन"),
            "School Transport", listOf("Student" to T, "Parent phone" to P, "Pickup point" to T, "Fee" to M, "Paid" to C), false),
        Template(listOf("donor", "donors", "blood group", "blood bank", "रक्तदान", "डोनर", "ब्लड ग्रुप"),
            "Blood Donors", listOf("Name" to T, "Phone" to P, "Blood group" to T, "Last donated" to D), false),
        Template(listOf("volunteer", "volunteers", "volunteer list", "seva", "sevak", "स्वयंसेवक", "सेवादार"),
            "Volunteers", listOf("Name" to T, "Phone" to P, "Task" to T, "Date" to D, "Done" to C), false),
        Template(listOf("rental", "rentals", "bike rental", "car rental", "on hire", "hire", "renting out"),
            "Rentals", listOf("Name" to T, "Phone" to P, "Item" to T, "Return by" to D, "Deposit" to M), true),
        Template(listOf("gift", "gifts", "gift register", "shagun", "moi", "presents", "उपहार", "शगुन", "नेग", "तोहफा", "तोहफे"),
            "Gift Register", listOf("From" to T, "Gift" to T, "Amount" to M, "Event" to T, "Date" to D), false),
        Template(listOf("guest list", "guests list", "guest", "mehmaan", "mehmaano", "mehman", "mehmano", "invite", "invites", "invitation", "invitations", "rsvp", "invitees", "मेहमानों की लिस्ट", "न्योता", "निमंत्रण"),
            "Guest List", listOf("Name" to T, "Phone" to P, "Guests" to N, "Coming" to C), false),
    )

    /** Lists people show to others: these make good one-page sites as well as apps. */
    private val pageTemplates = listOf(
        Template(listOf("menu", "food menu", "मेनू", "मेन्यू", "ಮೆನು"),
            "Menu", listOf("Dish" to T, "Price" to M, "Details" to T, "Available" to C), false),
        Template(listOf("price list", "rate list", "rate card", "price card", "रेट लिस्ट", "दाम की सूची", "कीमत की सूची"),
            "Price List", listOf("Item" to T, "Price" to M, "Details" to T), false),
        Template(listOf("catalogue", "catalog", "product list", "products list", "कैटलॉग", "प्रोडक्ट लिस्ट"),
            "Catalogue", listOf("Product" to T, "Price" to M, "Details" to T, "In stock" to C), false),
        Template(listOf("timetable", "time table", "class schedule", "टाइम टेबल", "टाइमटेबल", "समय सारणी"),
            "Timetable", listOf("Class" to T, "Day" to T, "Time" to T, "Teacher" to T), false),
    )

    /**
     * For a web page, what a shop or class shows to people, not what it writes down for itself:
     * a salon's page lists its services, not its appointments. Matched only when a page is asked for.
     */
    private val siteTemplates = listOf(
        Template(listOf("menu", "restaurant", "cafe", "café", "hotel", "canteen", "dhaba", "tiffin", "mess", "food", "bakery", "sweets", "sweet shop", "juice",
            "मेनू", "मेन्यू", "रेस्टोरेंट", "होटल", "ढाबा", "कैंटीन", "टिफिन", "खाना", "बेकरी", "मिठाई",
            "ಮೆನು", "ಹೋಟೆಲ್", "ಕ್ಯಾಂಟೀನ್", "ಊಟ", "ಉಪಾಹಾರ", "ದರ್ಶಿನಿ", "ಬೇಕರಿ", "ಸಿಹಿ"),
            "Menu", listOf("Dish" to T, "Price" to M, "Details" to T, "Available" to C), false),
        Template(listOf("services", "service", "salon", "saloon", "parlour", "parlor", "beauty", "spa", "barber", "repair", "repairs", "tailor", "tailoring", "clinic", "laundry", "cleaning", "plumber", "electrician",
            "सेवा", "सेवाएं", "सर्विस", "सैलून", "पार्लर", "रिपेयर", "मरम्मत", "दर्जी", "सिलाई", "क्लिनिक", "लॉन्ड्री",
            "ಸೇವೆ", "ಸಲೂನ್", "ಪಾರ್ಲರ್", "ರಿಪೇರಿ", "ಟೈಲರ್", "ಹೊಲಿಗೆ", "ಕ್ಲಿನಿಕ್"),
            "Services", listOf("Service" to T, "Price" to M, "Details" to T), false),
        Template(listOf("tuition", "tuitions", "coaching", "class", "classes", "school", "academy", "institute", "dance", "music", "yoga", "gym", "timetable", "time table",
            "ट्यूशन", "कोचिंग", "क्लास", "स्कूल", "अकादमी", "डांस", "संगीत", "योग", "टाइम टेबल",
            "ಟ್ಯೂಷನ್", "ಕೋಚಿಂಗ್", "ಕ್ಲಾಸ್", "ತರಗತಿ", "ಶಾಲೆ", "ನೃತ್ಯ", "ಸಂಗೀತ", "ಯೋಗ", "ವೇಳಾಪಟ್ಟಿ"),
            "Timetable", listOf("Class" to T, "Day" to T, "Time" to T, "Fee" to M), false),
        Template(listOf("wedding", "marriage", "party", "function", "event", "events", "invitation", "invite", "festival", "puja", "pooja",
            "शादी", "विवाह", "पार्टी", "समारोह", "कार्यक्रम", "न्योता", "निमंत्रण", "पूजा", "उत्सव",
            "ಮದುವೆ", "ಸಮಾರಂಭ", "ಕಾರ್ಯಕ್ರಮ", "ಆಮಂತ್ರಣ", "ಪಾರ್ಟಿ", "ಪೂಜೆ", "ಹಬ್ಬ"),
            "Event Schedule", listOf("Event" to T, "Date" to D, "Time" to T, "Place" to T), false),
        Template(listOf("price list", "rate list", "rate card", "rates", "prices", "रेट लिस्ट", "रेट", "दाम", "ದರ ಪಟ್ಟಿ", "ಬೆಲೆ ಪಟ್ಟಿ", "ರೇಟ್"),
            "Price List", listOf("Item" to T, "Price" to M, "Details" to T), false),
        Template(listOf("shop", "store", "products", "product", "catalogue", "catalog", "kirana", "grocery", "boutique", "clothes", "sarees", "saree", "jewellery", "jewelry", "handmade", "crafts", "pickles", "business",
            "दुकान", "किराना", "सामान", "प्रोडक्ट", "कपड़े", "साड़ी", "गहने", "अचार", "बिजनेस", "व्यापार",
            "ಅಂಗಡಿ", "ಕಿರಾಣಿ", "ಉತ್ಪನ್ನ", "ಬಟ್ಟೆ", "ಸೀರೆ", "ಆಭರಣ", "ಉಪ್ಪಿನಕಾಯಿ", "ವ್ಯಾಪಾರ"),
            "Catalogue", listOf("Product" to T, "Price" to M, "Details" to T, "In stock" to C), false),
    )

    /** Words asking for a page to show people, in any of the three languages. */
    private val SITE = arrayOf("website", "websites", "web site", "webpage", "web page", "web pages", "landing page", "online page", "online shop", "online store", "site for", "a site",
        "वेबसाइट", "वेब साइट", "वेबपेज", "वेब पेज", "साइट", "ವೆಬ್‌ಸೈಟ್", "ವೆಬ್ ಸೈಟ್", "ವೆಬ್‌ಪೇಜ್", "ವೆಬ್ ಪೇಜ್", "ವೆಬ್ ಪುಟ", "ಸೈಟ್")

    fun wantsSite(request: String): Boolean = has(normalise(request), *SITE)

    private val baseTemplates = everydayTemplates + pageTemplates + listOf(
        // an electricity or water meter: two readings, the units between them, and the bill they make
        Template(listOf("electric meter", "electricity meter", "meter reading", "meter readings", "water meter", "मीटर", "ಮೀಟರ್"),
            "Meter Readings", listOf("Month" to T, "Previous reading" to N, "Current reading" to N, "Units used" to N, "Bill" to M), false),
        Template(listOf("tailor", "tailors", "tailoring", "stitching", "stitch", "boutique", "blouse", "darzi", "silai", "alteration", "alterations", "दर्जी", "सिलाई", "टेलर", "बुटीक"),
            "Tailor Orders", listOf("Name" to T, "Item" to T, "Balance" to M, "Due" to D), true),
        Template(listOf("milk", "dairy", "doodh", "milkman", "दूध", "डेयरी"),
            "Milk Deliveries", listOf("Name" to T, "Quantity" to N, "Amount" to M, "Date" to D, "Paid" to C), false),
        Template(listOf("newspaper", "newspapers", "paper delivery", "paper boy", "water can", "water cans", "water jar", "water jars", "akhbar", "अखबार"),
            "Deliveries", listOf("Name" to T, "Address" to T, "Quantity" to N, "Amount" to M, "Date" to D, "Paid" to C), false),
        Template(listOf("tuition", "tution", "tuitions", "coaching", "students", "student", "tutor", "fee", "fees", "school fee", "school fees", "फीस", "ट्यूशन", "कोचिंग", "छात्र", "विद्यार्थी"),
            "Tuition Fees", listOf("Name" to T, "Class" to T, "Fee" to M, "Due" to D, "Paid" to C), true),
        Template(listOf("repair", "repairs", "repairing", "service centre", "service center", "servicing", "mechanic", "garage", "workshop", "मरम्मत", "रिपेयर", "मैकेनिक"),
            "Repair Jobs", listOf("Name" to T, "Device" to T, "Problem" to T, "Charge" to M, "Due" to D), true),
        Template(listOf("electrician", "plumber", "plumbing", "carpenter", "painter", "ac service", "cleaning", "pest control", "बिजली मिस्त्री", "प्लंबर", "बढ़ई"),
            "Service Jobs", listOf("Name" to T, "Work" to T, "Phone" to P, "Address" to T, "Charge" to M, "Date" to D), true),
        Template(listOf("credit", "udhar", "udhaar", "udhari", "khata", "loan", "loans", "lend", "lent", "borrow", "borrowed", "owe", "owes", "उधार", "खाता", "उधर खाता", "उधर खता", "खता", "क्रेडिट", "कर्ज"),
            "Credit Book", listOf("Name" to T, "Phone" to P, "Amount" to M, "Date" to D, "Paid" to C), false),
        Template(listOf("rent", "rents", "tenant", "tenants", "landlord", "pg", "paying guest", "hostel", "किराया", "किरायेदार", "हॉस्टल"),
            "Rent Book", listOf("Name" to T, "Room" to T, "Rent" to M, "Due" to D, "Paid" to C), true),
        Template(listOf("stock", "inventory", "warehouse", "godown", "grocery", "groceries", "kirana", "स्टॉक", "किराना", "गोदाम"),
            "Stock List", listOf("Item" to T, "Quantity" to N, "Price" to M), false),
        Template(listOf("expense", "expenses", "spending", "spend", "spent", "kharcha", "kharch", "budget", "खर्च", "खर्चा", "बजट"),
            "Expenses", listOf("Spent on" to T, "Amount" to M, "Date" to D, "Notes" to T), false),
        Template(listOf("bill", "bills", "electricity", "utility", "utilities", "emi", "emis", "installment", "installments", "बिल", "किस्त"),
            "Bills", listOf("Bill" to T, "Amount" to M, "Due" to D, "Paid" to C), true),
        Template(listOf("appointment", "appointments", "booking", "bookings", "slot", "slots", "salon", "saloon", "car wash", "bike wash", "car washing", "parlour", "parlor", "beauty", "spa", "barber", "अपॉइंटमेंट", "बुकिंग", "सैलून", "पार्लर"),
            "Appointments", listOf("Name" to T, "Phone" to P, "Service" to T, "Date" to D, "Amount" to M), true),
        Template(listOf("patient", "patients", "clinic", "doctor", "hospital", "opd", "मरीज", "क्लिनिक", "डॉक्टर"),
            "Patients", listOf("Name" to T, "Phone" to P, "Problem" to T, "Fee" to M, "Next visit" to D), true),
        Template(listOf("medicine reminder", "medicine reminders", "medicine schedule", "pill reminder", "pills", "dose", "doses", "dosage", "take medicine", "tablet reminder", "खुराक", "दवा याद", "दवा का समय", "दवाई याद", "दवाई का समय", "दवाई लेने", "दवा लेने", "ಔಷಧಿ ನೆನಪು", "ಔಷಧಿ ನೆನಪಿಸು", "ಮಾತ್ರೆ"),
            "Medicine Doses", listOf("Medicine" to T, "Dose" to T, "Time" to T, "Start" to D, "Taken" to C), true),
        Template(listOf("marks", "marksheet", "mark sheet", "exam results", "results", "grades", "report card", "test scores", "अंक", "नंबर कार्ड", "परिणाम", "ಅಂಕ", "ಫಲಿತಾಂಶ"),
            "Marks", listOf("Name" to T, "Subject" to T, "Marks" to N, "Out of" to N, "Date" to D), false),
        Template(listOf("medicine", "medicines", "tablet", "tablets", "pharmacy", "chemist", "medical store", "medical shop", "medical", "दवा", "दवाई", "दवाइयां", "मेडिकल"),
            "Medicines", listOf("Medicine" to T, "Quantity" to N, "Price" to M, "Expiry" to D), true),
        Template(listOf("gym", "fitness", "yoga", "membership", "memberships", "members", "जिम", "मेंबर"),
            "Members", listOf("Name" to T, "Phone" to P, "Fee" to M, "Due" to D, "Paid" to C), true),
        Template(listOf("attendance", "present", "absent", "hajri", "haziri", "हाजिरी", "उपस्थिति"),
            "Attendance", listOf("Name" to T, "Date" to D, "Present" to C), false),
        Template(listOf("salary", "salaries", "wage", "wages", "staff", "employee", "employees", "worker", "workers", "labour", "labor", "labourers", "mazdoor", "majdoor", "payroll", "वेतन", "तनख्वाह", "मजदूर", "मजदूरी", "कर्मचारी"),
            "Staff Wages", listOf("Name" to T, "Phone" to P, "Wage" to M, "Date" to D, "Paid" to C), false),
        Template(listOf("catering", "caterer", "wedding", "weddings", "event", "events", "event booking", "event bookings", "marriage", "marriage hall", "hall booking", "hall bookings", "party", "parties", "function", "functions", "decoration", "tent", "शादी", "कैटरिंग", "इवेंट", "पार्टी"),
            "Event Bookings", listOf("Name" to T, "Phone" to P, "Event date" to D, "Guests" to N, "Advance" to M, "Balance" to M), true),
        Template(listOf("photo", "photos", "photography", "photographer", "shoot", "shoots", "studio", "फोटो", "फोटोग्राफी"),
            "Photo Shoots", listOf("Name" to T, "Phone" to P, "Shoot date" to D, "Advance" to M, "Balance" to M), true),
        Template(listOf("production", "daily production", "manufacturing", "produced", "made and sold", "wastage"),
            "Production Log", listOf("Item" to T, "Made" to N, "Sold" to N, "Wasted" to N, "Date" to D), false),
        Template(listOf("cake", "cakes", "bakery", "bakers", "sweets", "sweet shop", "mithai", "केक", "बेकरी", "मिठाई"),
            "Cake Orders", listOf("Name" to T, "Phone" to P, "Item" to T, "Amount" to M, "Due" to D), true),
        Template(listOf("laundry", "dhobi", "ironing", "istri", "press", "dry clean", "dry cleaning", "धोबी", "इस्त्री", "प्रेस"),
            "Laundry", listOf("Name" to T, "Clothes" to N, "Amount" to M, "Ready by" to D, "Done" to C), true),
        Template(listOf("tiffin", "tiffins", "mess", "meal", "meals", "dabba", "lunch box", "टिफिन", "मेस"),
            "Tiffin Service", listOf("Name" to T, "Meals" to N, "Amount" to M, "Date" to D, "Paid" to C), false),
        Template(listOf("vegetable", "vegetables", "veggies", "sabzi", "sabji", "fruit", "fruits", "flower", "flowers", "सब्जी", "सब्ज़ी", "फूल"),
            "Daily Sales", listOf("Item" to T, "Quantity" to N, "Amount" to M, "Date" to D), false),
        Template(listOf("farm", "farming", "crop", "crops", "harvest", "kheti", "tractor rent", "tractor hire", "sowing", "fertilizer", "fertiliser", "seeds", "tractor", "खेती", "फसल", "खाद", "बीज"),
            "Farm Book", listOf("Crop" to T, "Quantity" to N, "Amount" to M, "Date" to D, "Notes" to T), false),
        Template(listOf("taxi", "cab", "auto", "rickshaw", "trip", "trips", "ride", "rides", "driver", "drivers", "vehicle", "vehicles", "fuel", "petrol", "diesel", "mileage", "टैक्सी", "ऑटो", "गाड़ी", "पेट्रोल", "डीजल"),
            "Trips", listOf("Trip" to T, "Kilometres" to N, "Amount" to M, "Date" to D), false),
        Template(listOf("library", "books", "book lending", "books lent", "lent books", "lend books", "lending books", "books i lent", "books given", "lending library", "किताब", "किताबें", "लाइब्रेरी"),
            "Library", listOf("Book" to T, "Name" to T, "Phone" to P, "Return by" to D, "Returned" to C), true),
        Template(listOf("donation", "donations", "chanda", "temple", "mandir", "charity", "trust", "दान", "चंदा", "मंदिर"),
            "Donations", listOf("Name" to T, "Amount" to M, "Date" to D, "Notes" to T), false),
        // one's own savings: what came in, what went, what was saved (a group's savings is the chit fund below)
        Template(listOf("my savings", "savings tracker", "saving tracker", "monthly savings", "personal savings", "track savings", "track my savings", "मेरी बचत"),
            "Savings", listOf("Month" to T, "Income" to M, "Expenses" to M, "Savings" to M), false),
        Template(listOf("chit", "chit fund", "committee", "kitty", "kitty party", "bc", "savings", "saving", "self help group", "shg", "चिट", "कमेटी", "किटी", "बचत"),
            "Savings Group", listOf("Name" to T, "Amount" to M, "Date" to D, "Paid" to C), true),
        Template(listOf("task", "tasks", "todo", "to do", "to-do", "chores", "work list"),
            "Tasks", listOf("Task" to T, "Due" to D, "Done" to C, "Notes" to T), true),
        Template(listOf("contacts", "contact list", "phone book", "phonebook", "address book", "संपर्क"),
            "Contacts", listOf("Name" to T, "Phone" to P, "Address" to T, "Notes" to T), false),
        Template(listOf("visitor", "visitors", "guest", "guests", "security gate", "entry register", "आगंतुक", "मेहमान"),
            "Visitors", listOf("Name" to T, "Phone" to P, "Purpose" to T, "Date" to D), false),
        Template(listOf("construction", "contractor", "building site", "cement", "material", "materials", "sand", "bricks", "निर्माण", "ठेकेदार", "सीमेंट"),
            "Site Materials", listOf("Material" to T, "Quantity" to N, "Amount" to M, "Date" to D, "Supplier" to T), false),
        Template(listOf("recharge", "recharges", "mobile recharge", "dth", "रिचार्ज"),
            "Recharges", listOf("Name" to T, "Phone" to P, "Amount" to M, "Date" to D), false),
        Template(listOf("cattle", "cow", "cows", "buffalo", "goats", "poultry", "chickens", "chicken farm", "eggs", "पशु", "गाय", "भैंस", "मुर्गी", "अंडे"),
            "Livestock", listOf("Animal" to T, "Quantity" to N, "Amount" to M, "Date" to D, "Notes" to T), false),
        Template(listOf("supplier", "suppliers", "vendor", "vendors", "wholesale", "wholesaler", "purchase", "purchases", "khareed", "खरीद", "सप्लायर"),
            "Purchases", listOf("Supplier" to T, "Item" to T, "Amount" to M, "Date" to D, "Paid" to C), false),
        Template(listOf("sales", "sale", "sold", "income", "earnings", "earning", "revenue", "collection", "collections", "galla", "बिक्री", "कमाई", "आमदनी", "गल्ला"),
            "Sales", listOf("Item" to T, "Quantity" to N, "Amount" to M, "Date" to D), false),
        Template(listOf("payment", "payments", "receipts", "receipt", "collections due", "भुगतान", "रसीद"),
            "Payments", listOf("Name" to T, "Amount" to M, "Date" to D, "Paid" to C, "Notes" to T), false),
        Template(listOf("accounts", "account", "hisab", "hisaab", "ledger", "bahi", "हिसाब", "बही"),
            "Accounts", listOf("Name" to T, "Amount" to M, "Date" to D, "Paid" to C, "Notes" to T), false),
        Template(listOf("orders", "order", "customers", "customer", "clients", "ऑर्डर", "ग्राहक"),
            "Orders", listOf("Name" to T, "Item" to T, "Amount" to M, "Date" to D), false),
    )

    /** Features that need the internet or hardware the app doesn't use. Left out of an app, never guessed. */
    private val unsupported = listOf(
        listOf("upi", "payment link", "online payment", "online payments", "accept payment", "accept payments", "take payment", "takes payment", "pay online", "gpay", "paytm", "phonepe", "पेमेंट", "ಯುಪಿಐ") to "taking payments",
        listOf("whatsapp", "sms", "send message", "send messages", "text message", "email", "e-mail", "मैसेज भेज", "ವಾಟ್ಸಾಪ್") to "sending messages",
        listOf("game", "games", "गेम", "ಗೇಮ್") to "games",
        listOf("video call", "play video", "watch video", "videos", "वीडियो", "ವೀಡಿಯೊ") to "video",
        listOf("map", "maps", "gps", "live location", "track location", "नक्शा", "ನಕ್ಷೆ") to "maps and location",
        listOf("chat", "chatting", "चैट", "ಚಾಟ್") to "chat",
        listOf("weather", "forecast", "मौसम", "ಹವಾಮಾನ") to "weather forecasts",
        listOf("calculator", "calculators", "कैलकुलेटर", "ಕ್ಯಾಲ್ಕುಲೇಟರ್") to "calculators",
        listOf("password", "passwords", "password manager", "पासवर्ड", "ಪಾಸ್‌ವರ್ಡ್") to "keeping passwords safe",
    )

    /** Every word of the unsupported phrases ("send", "messages", "upi"), so they never become an app's subject. */
    private val unsupportedWords: Set<String> by lazy { unsupported.flatMap { (ws, _) -> ws.flatMap { fold(it).split(" ") } }.toSet() }

    /** Words of the unsupported things this request actually names: "call" goes only when "video call" was said, not in "call log". */
    private fun unsupportedWordsIn(s: String): Set<String> =
        unsupported.flatMap { (ws, _) -> ws.filter { has(s, it) }.flatMap { fold(it).split(" ") } }.toSet()

    private val neverARegister = setOf("calculators", "keeping passwords safe")

    private fun unsupportedIn(s: String): List<String> =
        unsupported.filter { (words, _) -> words.any { has(s, it) } }.map { it.second }

    const val ERRAND = "That is something to do, not something to keep track of. Offgrid Studio makes apps that keep records. Say what you write down, like: \"an app for my bakery orders\"."

    private val errandStart = Regex("^(?:please |hey |ok |can you |could you |will you |i want to |i want you to )*" +
        "(?:play|book|call|phone|dial|send|open|launch|buy|search|google|navigate|translate|sing|watch|download|install|" +
        "share|text|whatsapp|email|recharge|set an alarm|set alarm|wake me|turn on|turn off|switch on|switch off|show me|tell me|" +
        "take a photo|take a picture|take a selfie|what is|what's|who is|how is|when is|where is)\\b")
    private val errandAlways = Regex("^(?:please |hey |ok |can you |could you |will you |i want to |i want you to )*" +
        "(?:play|book (?:a|an|the|me|my|tickets?)|dial|navigate|sing|set an alarm|set alarm|wake me|take a (?:photo|picture|selfie))\\b")
    private val errandHindi = listOf("चलाओ", "बजाओ", "बुक करो", "कॉल करो", "फ़ोन करो", "फोन करो", "भेजो", "खोलो", "गाना सुनाओ")
    private val keepWords = listOf("app", "apps", "track", "tracker", "tracking", "keep", "record", "records", "register", "list", "log",
        "note", "notes", "manage", "keeping", "bookkeeping", "ledger", "remind", "reminder", "reminders", "account", "accounts", "hisab", "hisaab", "khata",
        "entries", "entry", "column", "columns", "orders", "bookings", "customers", "sales", "stock", "inventory", "ऐप", "हिसाब", "खाता", "रिकॉर्ड", "लिस्ट", "ಆ್ಯಪ್", "ಲೆಕ್ಕ", "ದಾಖಲೆ", "ಪಟ್ಟಿ")

    /** A request to do something now (play, book, call) with no word about keeping track of anything. */
    internal fun isAnErrand(s: String): Boolean {
        val t = s.trim().lowercase(Locale.ROOT)
        val asks = errandStart.containsMatchIn(t) || errandHindi.any { t.contains(it) }
        if (!asks || has(t, *keepWords.toTypedArray())) return false
        // never a record, even when a ready-made kind fits a word in it ("book a cab" is not the Trips app)
        if (errandAlways.containsMatchIn(t)) return true
        return templateFor(t) == null
    }

    private fun declineFor(s: String): Declined? {
        unsupportedIn(s).firstOrNull()?.let { what ->
            return Declined(
                "Offgrid Studio can't do $what: it works offline with ready-made parts (lists, forms, totals, dates, reminders, NFC tags, fingerprint lock, sound triggers). Nothing was changed."
            )
        }
        return null
    }

    // ---------- fuzzy matching, for misheard or misspelt words ----------

    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    /** True if a word is a near spelling of a key: "tution" for "tuition", "inventry" for "inventory". */
    private fun near(word: String, key: String): Boolean {
        if (key.contains(' ') || key.any { isIndic(it) } || word.length < 6 || key.length < 6) return false
        if (word[0] != key[0]) return false
        val allowed = if (key.length >= 8) 2 else 1
        return kotlin.math.abs(word.length - key.length) <= allowed && distance(word, key) <= allowed
    }

    /** The template the request is about: most key words wins, exact before near spellings. */
    /** Label to request: one tap gives a working app when the person only said "make an app". */
    val starterPicks = listOf(
        "Orders" to "an app for my orders",
        "Customers" to "an app for my customers",
        "Stock" to "an app for my shop stock",
        "Expenses" to "an app for my expenses",
        "Udhar / credit" to "an app for udhar given to customers",
        "Fees" to "an app for tuition fees",
        "Attendance" to "an app for attendance",
        "Appointments" to "an app for appointments",
        "Milk" to "an app for milk deliveries",
        "Staff wages" to "an app for staff wages",
    )

    /**
     * Words the recogniser should expect: the request phrasing and every kind of app we know, so that
     * "an app for my bakery orders" isn't heard as "a lot for my bakery orders".
     */
    val speechHints: List<String> by lazy {
        (listOf("profit", "loss", "profit percent", "stock", "sold", "remaining", "expenses", "cost price", "selling price", "t-shirts",
            "make me an app", "build me an app", "an app for my", "app for", "keep track of", "orders", "customers",
            "with", "phone number", "due date", "remind me", "days before", "add a column", "lock it with fingerprint")
            + templates.flatMap { it.keys }.filter { k -> k.length >= 4 && k.all { it.isLetter() || it == ' ' } }
            + templates.map { it.name })
            .distinct().take(100)
    }

    private val genericTemplates = setOf("Orders", "Sales", "Accounts", "Daily Sales", "Diary")

    /** Kannada puts the columns first: "ಫೋನ್ ನಂಬರ್ ಇರುವ ಸಾಲದ ಆ್ಯಪ್" (a credit app having a phone number). */
    private val hindiWith = Regex(fold("(.+?)\\s+(?:के साथ|वाला|वाली|वाले)(?:\\s+|$)"))
    private val hindiClauseEnd = Regex(fold("(?:^|\\s)(?:बनाओ|बनाइए|बनाएं|बनाएँ|बना दो|बना|लिए|ऐप|एप|का|की|के)(?=\\s|$)|,"))
    private val kannadaWith = Regex(fold("(.+?)\\s+(?:ಜೊತೆಗೆ|ಜೊತೆ|ಸಹಿತ|ಇರುವ)(?:\\s+|$)(.*)$"))

    /**
     * The kind of app, read from what it is for. Words after "with …" describe columns and features
     * ("pottery classes with UPI payments" is not a payments app), so they count only when the front says nothing.
     */
    private fun templateFor(s: String): Template? {
        val t = templateFor0(s) ?: return null
        // "दूध वाले का हिसाब": the milk round, not plain accounts
        if (t.name in genericTemplates) templateIn(s)?.takeIf { it.name !in genericTemplates }?.let { return it }
        return t
    }

    private fun templateFor0(s: String): Template? {
        kannadaWith.find(s)?.let { m ->
            val about = m.groupValues[2].trim()
            if (about.isNotEmpty()) templateIn(about)?.let { return it }
        }
        // "ग्राहक का नाम … के साथ उधार खाता बनाओ": in Hindi the kind of app is said after the list
        Regex(fold("(?:के साथ|वाला|वाली|वाले)\\s+(.+)$")).find(s)?.let { m -> templateIn(m.groupValues[1].split(Regex(fold("याद|लॉक"))).first())?.let { return it } }
        val front = s.split(Regex(fold("\\b(with|having|containing|including)\\b|जिसमें|जिसमे|के साथ"))).first().trim()
        if (front.length < s.length) {
            templateIn(front)?.let { return it }
            if (subjectOf(front).isNotEmpty()) return null
        }
        return templateIn(s)
    }

    private fun siteTemplateFor(s: String): Template? {
        val hits = siteTemplates.map { t -> t to t.keys.count { has(s, it) } }.filter { it.second > 0 }
        if (hits.isEmpty()) return null
        val best = hits.maxOf { it.second }
        // on a tie the word said last names the thing: "bakery shop" is a shop
        return hits.filter { it.second == best }.map { it.first }
            .maxBy { t -> t.keys.filter { has(s, it) }.maxOf { s.lastIndexOf(fold(it)) } }
    }

    private val strongKinds = setOf("Meter Readings", "Attendance", "Marks", "Medicine Doses")

    private fun templateIn(s: String): Template? {
        // "pick up" alone means a school run; next to a trade ("pick up the shirt" at a tailor) it is only a verb
        val weak = setOf("pickup", "pick up", "booking", "bookings", "fee", "fees")
        val strong = templates.map { t -> t to t.keys.count { it !in weak && has(s, it) } }.filter { it.second > 0 }
        val exact = strong.ifEmpty { templates.map { t -> t to t.keys.count { has(s, it) } }.filter { it.second > 0 } }
        if (exact.isNotEmpty()) {
            // On a tie, the word said last names the thing: "flower shop orders" is about orders.
            val head = s.substringBefore(" with ").substringBefore(" having ")
            fun lastAt(t: Template) = t.keys.filter { has(s, it) }.maxOfOrNull { head.lastIndexOf(it) } ?: -1
            // what is being kept beats who it is for: "attendance for my tuition class" is attendance
            exact.firstOrNull { it.first.name in strongKinds }?.let { return it.first }
            val pool = exact.filter { it.first.name !in genericTemplates }.ifEmpty { exact }
            val best = pool.maxOf { it.second }
            val tied = pool.filter { it.second == best }.map { it.first }
            if (tied.size == 1) return tied[0]
            // A specific trade ("tailoring orders") beats a catch-all; between equals, the last word wins.
            val specific = tied.filter { it.name !in genericTemplates }
            return (specific.ifEmpty { tied.filter { it.name != "Accounts" }.ifEmpty { tied } }).maxBy { lastAt(it) }
        }
        val words = s.split(" ").filter { it.length >= 5 && it !in intentWords }
        return templates.firstOrNull { t -> t.keys.any { k -> words.any { w -> near(w, k) } } }
    }

    // ---------- what the request is about, when no template fits ----------

    /** Words that ask for an app but don't say what it is for. */
    private val intentWords = listOf(
        "make", "made", "create", "build", "built", "design", "generate", "give", "need", "want", "wanted", "would", "like", "can", "could",
        "you", "me", "i", "we", "us", "please", "pls", "plz", "kindly", "just", "simple", "small", "little", "nice", "good", "basic", "easy",
        "app", "apps", "application", "applications", "software", "tool", "system", "tracker", "manager", "register", "list", "records",
        "record", "book", "diary", "log", "sheet", "track", "tracking", "manage", "managing", "keep", "keeping", "maintain", "note", "notes",
        "store", "save", "count", "handle", "organise", "organize", "all", "every", "each", "daily", "our", "your", "mine", "about",
        "hello", "hi", "hey", "ok", "okay", "so", "um", "uh", "hmm", "that", "this", "which", "where", "which", "some", "any", "thing", "things",
        "is", "are", "be", "will", "should", "do", "does", "on", "at", "by", "from", "of", "up", "down", "one", "kind", "type", "sort",
        // How "an app" often comes back from a recogniser: "a lot", "an ap", "and up", "happ".
        "lot", "lots", "ap", "aap", "happ", "apt", "ab", "and", "a", "an", "the", "it", "nap", "ape", "naps",
        "their", "them", "they", "his", "her", "its", "he", "she", "my", "who", "whom", "whose", "how", "many", "much", "sell", "sells", "run", "runs", "teach", "home", "need", "needs", "help", "remember",
        // Verbs a cut-off hearing can leave behind ("Put", "Get"): never the thing an app is for.
        "put", "get", "got", "go", "let", "set", "show", "start", "open", "add", "tell", "say", "said", "want", "wants",
        // half-heard speech: ordinary words that are never what an app is for ("it means", "I know", "is it")
        "is", "are", "was", "were", "be", "been", "am", "means", "mean", "meant", "know", "think", "see", "look", "going", "gonna",
        "wanna", "gotta", "do", "does", "did", "have", "has", "had", "will", "shall", "should", "must", "may", "might", "yes", "no",
        "not", "now", "then", "there", "here", "what", "why", "how", "when", "who", "well", "right", "sure", "really", "very", "too",
        "बनाओ", "बना", "बनाइए", "बनाएं", "बनादो", "दो", "दीजिए", "ऐप", "एप", "एप्लीकेशन", "मेरे", "मेरी", "मेरा", "हमारे", "हमारी", "हमारा", "मुझे",
        "लिए", "चाहिए", "एक", "का", "की", "के", "को", "रखने", "रखो", "लिखने", "वाला", "वाली", "हिसाब", "प्लीज", "कृपया", "नमस्ते",
        "ಮಾಡಿ", "ಮಾಡು", "ಮಾಡಿಕೊಡಿ", "ಮಾಡಿಕೊಡು", "ತಯಾರಿಸಿ", "ಕೊಡಿ", "ಬೇಕು", "ನನಗೆ", "ನನ್ನ", "ನಮ್ಮ", "ನಮಗೆ", "ಒಂದು", "ಆ್ಯಪ್", "ಆಪ್",
        "ಅಪ್ಲಿಕೇಶನ್", "ಆಪ್ಲಿಕೇಶನ್", "ಇಡಲು", "ಇಡಬೇಕು", "ಇಡುವ", "ದಯವಿಟ್ಟು", "ನಮಸ್ಕಾರ", "ಲೆಕ್ಕ", "ಯಾರು", "ಎಷ್ಟು", "ಕೊಡಬೇಕು",
        "ಮತ್ತು", "ಎಲ್ಲಾ", "ಪ್ರತಿ", "ಇದು", "ಅದು", "ಬರೆಯಲು", "ನೋಡಲು",
        // a page is how it is shown, not what it is about
        "website", "websites", "web", "site", "webpage", "page", "pages", "landing", "online", "वेबसाइट", "वेब", "साइट", "वेबपेज", "पेज",
        "ವೆಬ್‌ಸೈಟ್", "ವೆಬ್", "ಸೈಟ್", "ವೆಬ್‌ಪೇಜ್", "ಪೇಜ್", "ಪುಟ",
    ).map { fold(it) }.toSet()

    private val people = setOf("customers", "clients", "students", "members", "patients", "workers", "guests", "visitors", "people", "friends",
        "family", "players", "team", "kids", "children", "employees", "staff", "tenants", "parents", "buyers", "sellers", "suppliers",
        "vendors", "dealers", "agents", "drivers", "volunteers", "trainees", "learners", "devotees", "residents", "neighbours", "neighbors", "users", "contacts")
    private val moneyWords = setOf("payments", "payment", "money", "cash", "transactions", "fund", "funds", "dues", "fees", "fines", "deposits", "profit", "loss", "tips", "commission")
    private val timeWords = setOf("meetings", "meeting", "sessions", "session", "visits", "visit", "schedule", "schedules", "classes", "shifts",
        "practice", "matches", "match", "exams", "exam", "birthdays", "birthday", "anniversaries", "reminders", "deadlines", "plans", "trainings", "lessons")
    private val thingWords = setOf("products", "product", "items", "item", "goods", "parts", "tools", "equipment", "assets", "clothes", "shoes",
        "toys", "plants", "spares", "stationery", "gadgets", "phones", "bags", "bottles", "boxes", "furniture", "collection", "stamps", "coins",
        "shirts", "shirt", "t-shirts", "tshirts", "shorts", "garments", "jeans", "sarees", "dresses", "kurtas", "inventory")

    /** The subject words in "app for my flower shop" → [flower, shop]. Empty if the request names nothing. */
    fun subjectOf(s: String): List<String> {
        var t = s
        // cut at the parts that describe features or columns, not the subject
        t = t.split(Regex(fold("\\b(with|having|containing|that|which|where|and remind|remind|reminder|reminding|lock|locked|fingerprint|nfc|including)\\b|जिसमें|जिसमे|साथ|याद"))).first()
        val en = Regex("(?:for|of|about|to track|to manage|to keep|to record|to maintain|to note|to store|to count|to handle|track of|track|manage|record|maintain|log)\\s+(.+)$").find(t)
        if (en != null) t = en.groupValues[1]
        val hi = Regex(fold("(.+?)\\s+(?:के|की|का)\\s+(?:लिए|हिसाब)")).find(t)
        if (hi != null) t = hi.groupValues[1]
        kannadaWith.find(t)?.let { m -> if (m.groupValues[2].isNotBlank()) t = m.groupValues[2] }
        t = t.split(Regex(fold("ನೆನಪಿಸ|ಜ್ಞಾಪನೆ|ರಿಮೈಂಡರ್|ಲಾಕ್|ಬೆರಳಚ್ಚು"))).first()
        val words = t.split(" ").map { withoutEnding(it.trim()) }.filter { it.isNotEmpty() && it !in intentWords && it !in fillerWords && it.length > 1 }.take(4)
        // "make me a name" is how "make me an app" often comes back from a recogniser: not a subject.
        return if (words == listOf("name")) emptyList() else words
    }

    private fun genericColumns(subject: List<String>): Pair<List<Pair<String, FieldType>>, Boolean> {
        val head = subject.lastOrNull().orEmpty()
        return when {
            subject.any { it in moneyWords } -> listOf("Name" to T, "Amount" to M, "Date" to D, "Paid" to C) to false
            head in people || subject.any { it in people } -> listOf("Name" to T, "Phone" to P, "Date" to D, "Notes" to T) to false
            subject.any { it in timeWords } -> listOf("Name" to T, "Date" to D, "Place" to T, "Notes" to T, "Done" to C) to true
            subject.any { it in thingWords } -> listOf("Item" to T, "Quantity" to N, "Price" to M, "Notes" to T) to false
            else -> listOf("Name" to T, "Date" to D, "Notes" to T, "Done" to C) to false
        }
    }

    private fun titleCase(words: List<String>) = words.joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } }

    // ---------- building a new app ----------

    /** How well a request was understood: used to pick the best of the recogniser's guesses. */
    fun score(request: String): Int {
        val s = normalise(request)
        if (s.isBlank()) return 0
        // a calculator, counter, timer, quiz or checklist it can build is understood as fully as a register
        if (runCatching { toolFor(s, request) }.getOrNull() is Built) return 4
        if (templates.any { t -> t.keys.any { has(s, it) } }) return 4
        if (explicitFields(s).isNotEmpty()) return 3
        if (templateFor(s) != null) return 2
        if (subjectOf(s).isNotEmpty()) return 1
        return 0
    }

    /** Of several ways a sentence was heard, the one the planner understands best (the first on a tie). */
    fun bestOf(heard: List<String>): String = heard.filter { it.isNotBlank() }.maxByOrNull { score(it) } ?: heard.firstOrNull().orEmpty()

    fun build(request: String): Result {
        val s = withoutCalculator(normalise(request))
        if (s.isBlank()) return Declined("I didn't hear a request. Try: \"Make me an app for my tailoring orders\".")

        // Not a register at all: say so before any guess turns it into one.
        // Tools (a calculator, a counter, a timer) and practice apps (a quiz, a checklist): their own kind of app.
        toolFor(normalise(request), request)?.let { return it }
        unsupportedIn(s).firstOrNull { it in neverARegister }?.let { return declineFor(s)!! }
        // Something to do, not something to keep ("play music", "book a flight"): say so instead of making a notes app.
        if (isAnErrand(s)) return Declined(ERRAND, starterPicks)
        val understood = mutableListOf<String>()
        val site = has(s, *SITE)
        // A page shows people what is offered: the page kinds come first, then a plain list with prices.
        val template = if (site) (siteTemplateFor(s) ?: templateFor(s)?.takeIf { it in pageTemplates }) else templateFor(s)
        val explicit = explicitFields(withoutCalculator(normalise(request, commas = true)))
            .ifEmpty { spokenFields(s).map { Field(it.first, it.second) } }
            .ifEmpty { sentenceFields(withoutCalculator(normalise(request, commas = true))) }
            .map { countedOrRate(it) }
            .let { tidyAsked(it, normalise(request, commas = true)) }
            .let { fs -> typedBySaying(fs, normalise(request)) }
        val choices = explicit.filter { it.options.isNotEmpty() }.associate { it.first to it.options }.toMutableMap()
        val subject = subjectOf(s)
        val leftOut = unsupportedIn(s)
        val cols = mutableListOf<Pair<String, FieldType>>()
        var reminderByDefault = false

        if (template != null) {
            cols += template.cols
            reminderByDefault = template.reminder
            understood += "Kind of app: ${template.name}"
        } else if (site && explicit.isEmpty()) {
            cols += listOf("Item" to T, "Price" to M, "Details" to T)
            understood += "Kind of app: a list to show on the page"
        } else if (explicit.isEmpty()) {
            val meaningful = subject.filter { it !in unsupportedWordsIn(s) }
            if (meaningful.isEmpty() && has(s, "notes", "note", "notebook", "notepad", "note pad", "नोट्स", "नोट", "ಟಿಪ್ಪಣಿ", "ನೋಟ್ಸ್")) {
                cols += listOf("Title" to T, "Note" to T, "Date" to D)
                understood += "Kind of app: Notes"
            } else if (meaningful.isEmpty()) {
                if (leftOut.isNotEmpty()) return declineFor(s)!!
                return Declined("What should the app keep track of? Pick one below, or say it like: \"an app for my flower shop orders\".", starterPicks)
            } else {
                val (generic, remind) = genericColumns(meaningful)
                cols += generic
                reminderByDefault = remind
                understood += "Kind of app: ${titleCase(meaningful)} (made from your words)"
            }
        }

        // Fields named explicitly: "with name, phone and balance", "columns name item due"
        fun words(n: String) = n.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        // whose it is matters for a father's or guardian's name; "customer name" is still the Name
        fun core(n: String) = words(n).filter { it !in owners || it in setOf("father", "mother", "guardian", "parent") }
            .map { w -> if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w }
            // "purchase price" and "buying price" are the Cost price; "sale price" is the Selling price
            .map { w -> when (w) { "purchase", "buying", "bought" -> "cost"; "sale", "sales", "sell" -> "selling"; "people", "person", "persons", "pax" -> "guest"; "tiffin" -> "meal"; else -> w } }
        val renamed = mutableSetOf<String>()
        fun covers(c: Pair<String, FieldType>, f: Pair<String, FieldType>) =
            c.first.equals(f.first, true) || (core(f.first).isNotEmpty() && core(c.first).containsAll(core(f.first))) ||
                words(c.first).containsAll(words(f.first)) ||
                words(c.first).joinToString("").startsWith(words(f.first).joinToString("")) ||
                // "room number" is the Room the kind of app has
                (c.first !in renamed && words(f.first).size == 2 && words(f.first).last() in setOf("number", "no", "details", "id") && words(f.first).first() == words(c.first).joinToString(" ")) ||
                // the kind of app already has its date: any date for "date", one that isn't the entry's own date for "due"
                (template != null && f.second == FieldType.DATE && c.second == FieldType.DATE && (f.first == "Date" || (f.first == "Due" && c.first != "Date")))
        fun stem(w: String) = w.lowercase(Locale.ROOT).take(4)
        fun put(i: Int, f: Field) {
            cols[i] = f.first to (if (f.options.isNotEmpty()) cols[i].second else if (cols[i].second == FieldType.TEXT || f.second == cols[i].second) f.second else cols[i].second)
            renamed += f.first
        }
        explicit.forEach { fld ->
            val f = fld.first to fld.second
            // the box the kind of app has, under the person's own word: "borrower" for Name, "veg" for Item, "Rate" for Price,
            // "Salary" for Wage, "EMI amount" for Amount, "Return date" for Return by
            // "guest name" is the Name, never the Guests count
            val hit = cols.firstOrNull { covers(it, f) && !(fld.naming && it.second != FieldType.TEXT) }
            if (hit != null && fld.options.isNotEmpty()) choices[hit.first] = fld.options
            if (hit == null) {
                val slot = listOf(
                    { if (!fld.naming) null else (if (fld.first.lowercase(Locale.ROOT) in ROLE_WORDS) listOf("Name") else listOf("Item", "Name"))
                        .firstNotNullOfOrNull { k -> cols.indexOfFirst { it.first == k && it.first !in renamed }.takeIf { it >= 0 } } },
                    { if (fld.naming || fld.kind == fld.first) null else cols.indexOfFirst { it.first == fld.kind && it.first !in renamed }.takeIf { it >= 0 } },
                    { if (fld.second != FieldType.DATE) null else cols.indexOfFirst { c -> c.second == FieldType.DATE && c.first != "Date" && c.first !in renamed &&
                        words(c.first).any { a -> words(fld.first).any { b -> b != "date" && a.length >= 4 && b.length >= 4 && (stem(a) == stem(b) || DATE_SAME.any { g -> stem(a) in g && stem(b) in g }) } } }.takeIf { it >= 0 } },
                    { if (fld.naming || words(fld.first).size != 2 || fld.second == FieldType.DATE) null else cols.indexOfFirst { c -> c.first !in renamed && c.second == fld.second &&
                        c.first.equals(words(fld.first).last(), true) }.takeIf { it >= 0 } },
                    // "pet records with name breed and photo": the name the person asked for is the kind's own name box (Pet), not a second one
                    { if (template == null || !(fld.naming || fld.first == "Name") || cols.isEmpty() || cols[0].second != FieldType.TEXT || cols[0].first in renamed ||
                        explicit.any { e -> e !== fld && e.first.equals(cols[0].first, true) }) null else 0 },
                ).firstNotNullOfOrNull { it() }
                if (slot != null) { put(slot, fld); return@forEach }
            }
        }
        explicit.map { it.first to it.second }.forEach { f ->
            // "balance" in a credit book is what the Amount already holds; "daily wage" is the Wage
            val renameTo = when {
                f.first == "Balance" && template?.name in setOf("Credit Book", "Orders", "Accounts") && explicit.none { it.first.startsWith("Amount ") } -> "Amount"
                // "price" in cake orders is the Amount the template has
                f.first in setOf("Price", "Charge", "Total") && explicit.none { it.first == "Amount" } && template?.name !in genericTemplates && template?.cols?.none { it.first in setOf("Price", "Charge", "Total") } == true -> "Amount"
                f.first.equals("Daily wage", true) || f.first.equals("Daily Wage", true) -> "Wage"
                else -> null
            }
            if (renameTo != null) {
                val i = cols.indexOfFirst { it.first == renameTo }
                if (i >= 0 && cols.none { it.first.equals(f.first, true) }) { cols[i] = f.first.replaceFirstChar { it.titlecase(Locale.ROOT) }.let { n -> if (n == "Daily Wage") "Daily wage" else n } to cols[i].second; return@forEach }
            }
            val already = cols.any { c -> covers(c, f) }
            if (!already) {
                cols += f
                understood += "Column asked for: ${f.first}"
            }
        }
        // A list of four or more columns is what the person wants, in the order said: the kind of app only adds
        // its name box and its date when the list has none.
        var misfit = false
        if (template != null && explicit.size >= 4) {
            val said = explicit.map { it.first to it.second }
            fun at(c: Pair<String, FieldType>) = said.indexOfFirst { f -> covers(c, f) }
            val first = cols.firstOrNull()
            // only the catch-all boxes go; what the trade needs (a repair shop's Device) stays
            val weak = setOf("Amount", "Paid", "Item", "Notes", "Present", "Status", "Problem", "Next visit", "Marks", "Topic", "Task", "Done", "Score", "Result", "Phone", "Fee", "Address")
            // a kind that fits half or less of what was listed is the wrong kind ("laundry" is not Stock & Profit, "car loan EMI" is
            // not a Vehicle Log): only the list is kept, with a name box and a date when the list has none
            misfit = template.cols.indices.count { i -> i < cols.size && at(cols[i]) >= 0 } * 2 <= template.cols.size
            val keepName = said.none { it.second == FieldType.TEXT }
            var dateKept = said.any { it.second == FieldType.DATE }
            if (explicit.size >= 4 || misfit) cols.removeAll { c -> when {
                at(c) >= 0 -> false
                c.first in weak || (c == first && c.first == "Name" && said.any { it.second == FieldType.TEXT }) -> true
                !misfit -> false
                c == first && c.second == FieldType.TEXT && keepName -> false
                c.second == FieldType.DATE && !dateKept -> { dateKept = true; false }
                else -> true
            } }
            if (misfit) {
                // the wrong kind lends nothing more: not its reminder, not its "Due" for a plain "date" (a split bill has no due day)
                reminderByDefault = false
                val dueSaid = has(s, "due", "deadline", "delivery", "deliver", "ready", "return", "expiry", "expires", "last date", "pay by", "next", "देय", "डिलीवरी", "अंतिम तारीख", "आखिरी तारीख", "वापसी", "ಬಾಕಿ", "ಡೆಲಿವರಿ", "ಕೊನೆಯ ದಿನಾಂಕ", "ಹಿಂತಿರುಗಿಸುವ")
                if (!dueSaid) cols.indexOfFirst { it.first == "Due" && it.second == FieldType.DATE }.takeIf { it >= 0 && cols.none { c -> c.first == "Date" } }
                    ?.let { i -> cols[i] = "Date" to FieldType.DATE }
                // and the list keeps the order it was said in; a name box it added stays in front
                val ordered = cols.sortedBy { c -> at(c) }
                cols.clear(); cols.addAll(ordered)
            }
        }
        // a walk log of date, steps and distance needs no name box: its date is the title
        if (cols.none { it.second == FieldType.TEXT } && !(explicit.size >= 3 && cols.any { it.second == FieldType.DATE })) cols.add(0, "Name" to FieldType.TEXT)
        if (template == null && cols.none { it.second == FieldType.DATE }) cols += "Date" to FieldType.DATE

        // "vaccine date … next vaccine": the next date sits right after the last one, as it was said
        cols.toList().filter { it.second == FieldType.DATE && it.first.startsWith("Next ") }.forEach { nx ->
            val w = nx.first.removePrefix("Next ").lowercase(Locale.ROOT)
            val last = cols.indexOfFirst { c -> c !== nx && c.second == FieldType.DATE && w in c.first.lowercase(Locale.ROOT) }
            if (last >= 0 && cols.indexOf(nx) < last) { cols.remove(nx); cols.add(cols.indexOfFirst { c -> c !== nx && c.second == FieldType.DATE && w in c.first.lowercase(Locale.ROOT) } + 1, nx) }
        }
        val taken = mutableSetOf<String>()
        // "available" or "in stock" with nothing counted is a yes / no: is the dish or item on offer today
        val counted = cols.any { it.second == FieldType.NUMBER }
        val typed = cols.mapIndexed { i, (n, t) ->
            val opts = choices[n].orEmpty()
            val yesNo = !counted && i > 0 && t == FieldType.TEXT && opts.size < 2 && n.lowercase(Locale.ROOT) in setOf("available", "availability", "in stock", "out of stock", "available today")
            Column(Column.keyFor(n, taken).also { taken += it }, n, if (opts.size >= 2) FieldType.CHOICE else if (yesNo) FieldType.CHECK else t, required = i == 0, options = opts)
        }
        val asked = explicit.map { it.first }.toSet()
        val columns0 = perSums(s, meterSums(s, withSums(s, withCalculations(s, typed, understood, asked), understood, asked), understood), understood)
        val columns = statedSums(normalise(request), columns0, understood)
            // a box that is already one of a dropdown's choices ("Finished" beside Status reading / finished) is not asked twice
            .let { cs -> cs.filterNot { c -> c.name !in asked && c.formula == null && cs.any { d -> d.type == FieldType.CHOICE && d.options.any { o -> o.equals(c.name, true) } } } }
            // "sweet shop orders customer name …": the kind's own word ("Orders") is not a box of its own
            .let { cs -> cs.filterNot { c -> c.formula == null && template != null && cs.size > 3 && c.type == FieldType.NUMBER && c.name in setOf("Orders", "Bookings", "Sales", "Customers", "Records", "Entries") &&
                c.name.equals(template.name.substringAfterLast(' '), true) } }
        // A page lists prices; adding them up means nothing to the people reading it. Profit is the total that matters.
        // with GST in the app, what is kept is the profit after it
        val money = if (site || template?.name in setOf("Price List", "Menu", "Catalogue", "Timetable")) null else columns.firstOrNull { it.name == "Profit after GST" } ?: columns.firstOrNull { it.formula != null && it.type == FieldType.MONEY } ?: columns.firstOrNull { it.type == FieldType.MONEY && !it.name.equals("Advance", true) }
            ?: columns.firstOrNull { it.type == FieldType.MONEY }
        // "due date with reminder": the reminder is for the due date, not the day it was written
        val date = columns.firstOrNull { it.type == FieldType.DATE && it.name.contains("due", true) && has(s, "due", "देय", "ಬಾಕಿ") }
            // "next service date reminder": the reminder is for the next one
            ?: columns.firstOrNull { it.type == FieldType.DATE && it.name.startsWith("Next ", true) && wantsNext(s) }
            ?: columns.firstOrNull { it.type == FieldType.DATE }

        var reminder: Reminder? = null
        val wantsReminder = has(s, *REMIND)
        // "remind me what I paid the last time / when I made a similar payment": a look back, not an alarm.
        val mday = if (wantsReminder) monthDay(s) else null
        val recall = mday == null && money != null && (has(s, *RECALL) || (wantsReminder && (template?.reminder == false || has(s, *PAID)) && daysBefore(s) == null && !has(s, "due", "देय", "ಬಾಕಿ")))
        if (recall) {
            understood += "Similar entries: shows what you paid before, when, and how often"
            understood += "Reminds you the day before a repeat payment is usually due"
        }
        val alarm = wantsReminder && (!recall || daysBefore(s) != null || has(s, "due", "देय", "ಬಾಕಿ")) && !(lowStockAsked(s) && columns.any { it.name == "Reorder at" } && daysBefore(s) == null)
        if (mday != null) {
            reminder = Reminder(date?.key ?: "", 0, mday)
            understood += "Reminder every month on the ${ordinal(mday)}"
        } else if (date != null && (alarm || (reminderByDefault && !recall))) {
            reminder = Reminder(date.key, daysBefore(s) ?: 1)
            understood += "Reminder ${reminder.daysBefore} day(s) before ${date.name}"
        }
        val nfc = has(s, "nfc", "tag", "tags", "sticker", "टैग", "स्टिकर", "ಟ್ಯಾಗ್")
        val lock = has(s, "fingerprint", "lock", "locked", "private", "password", "secure", "फिंगरप्रिंट", "लॉक", "ಬೆರಳಚ್ಚು", "ಫಿಂಗರ್‌ಪ್ರಿಂಟ್", "ಲಾಕ್")
        if (nfc) understood += "Open entries with an NFC tag"
        if (lock) understood += "Fingerprint lock"
        money?.let { understood += "Total of ${it.name}" }
        leftOut.forEach { understood += "Left out: $it (needs the internet). You can still note it down here." }
        if (site) understood += "Web page made from your entries: it opens in any browser without internet, and you can share it as a file"

        // A page carries the business's own name ("Sharma Bakery"); words that only say the kind ("salon") don't make one.
        val ownName = subject.filter { it !in unsupportedWordsIn(s) }
            .takeIf { site && it.isNotEmpty() && it.size <= 3 && it.none { w -> w.any { c -> isIndic(c) } } }
            ?.takeIf { ws -> template == null || ws.any { w -> template.keys.none { k -> fold(k) == w || fold(k).startsWith(w) } } }
            ?.let { titleCase(it) }
        val trade = tradeOf(s)
        val name = explicitName(request)
            ?: ownName
            ?: (if (misfit && trade == null && subject.none { w -> w.any { c -> isIndic(c) } } &&
                // "visitor" adds nothing to Visitors; "split bills" says more than Bills
                !(template!!.name.split(" ").size == subject.size && subject.all { w -> template.name.lowercase(Locale.ROOT).split(" ").any { t -> t.take(4) == w.take(4) } })) titleCase(subject.filter { it !in unsupportedWordsIn(s) }.take(3)).ifEmpty { null } else null)
            ?: trade?.let { tr -> tradeName(tr, if (understood.contains("Kind of app: Stock & Profit")) "Stock & Profit" else template?.name) }
            ?: "Stock & Profit".takeIf { understood.contains("Kind of app: Stock & Profit") }
            ?: template?.let { t -> nameFor(t, subject) }
            ?: (if (understood.contains("Kind of app: Notes")) "Notes" else null)
            ?: titleCase(subject.filter { it !in unsupportedWordsIn(s) }.take(3)).ifEmpty { "My Records" }
        // "gym members", "pet clinic patients": the place said goes in front of a template's plain name
        val placed = if (site || explicitName(request) != null || ownName != null || name.split(" ").size > 2) name else
            PLACES.firstOrNull { pl -> Regex("\\b$pl\\b").containsMatchIn(s) }
                ?.takeIf { pl -> pl.split(" ").none { w -> name.lowercase(Locale.ROOT).contains(w) } }
                ?.let { pl -> "${titleCase(pl.split(" "))} $name" } ?: name
        val plan = AppPlan(
            name = placed,
            columns = columns,
            totalKey = money?.key,
            reminder = reminder,
            nfc = nfc,
            lock = lock,
            source = "voice",
            site = site,
            recall = recall,
        )
        return Built(plan, understood)
    }

    // ---------- tools and practice apps ----------

    private val RECORDY = arrayOf("track", "register", "record", "records", "entries", "ledger", "khata", "hisab", "stock", "sold",
        "inventory", "sales", "orders", "customers", "हिसाब", "खाता", "ಲೆಕ್ಕ")
    private val CALCULATOR = arrayOf("calculator", "calculators", "calculate", "calculation", "converter", "convert", "कैलकुलेटर", "ಕ್ಯಾಲ್ಕುಲೇಟರ್")
    private val COUNTER = arrayOf("counter", "tally", "clicker", "tap to count", "tasbih", "tasbeeh", "jaap", "japa", "mala counter",
        "headcount", "head count", "गिनती", "काउंटर", "ಎಣಿಕೆ", "ಕೌಂಟರ್")
    private val TIMER = arrayOf("timer", "stopwatch", "stop watch", "countdown", "count down", "टाइमर", "स्टॉपवॉच", "ಟೈಮರ್")
    private val QUIZ = arrayOf("quiz", "quizzes", "flashcard", "flashcards", "flash card", "flash cards", "question bank",
        "practice questions", "spelling test", "vocabulary", "क्विज", "क्विज़", "प्रश्नोत्तरी", "ರಸಪ್ರಶ್ನೆ")
    private val CHECKLIST = arrayOf("checklist", "checklists", "check list", "tick list", "चेकलिस्ट", "ಚೆಕ್‌ಲಿಸ್ಟ್", "ಚೆಕ್ಲಿಸ್ಟ್")
    private val DAILY = arrayOf("daily", "every day", "everyday", "every morning", "each day", "routine", "रोज़", "रोज", "रोजाना",
        "ದಿನಾ", "ಪ್ರತಿದಿನ")

    private fun num(key: String, name: String, money: Boolean = false) = Column(key, name, if (money) FieldType.MONEY else FieldType.NUMBER)
    private fun out(key: String, name: String, f: String, money: Boolean = false) =
        Column(key, name, if (money) FieldType.MONEY else FieldType.NUMBER, formula = f)

    /** Ready-made calculators: the words that ask for one, its name, its boxes and what it works out. */
    private class Calc(val words: List<String>, val name: String, val cols: List<Column>)
    private val calculators by lazy { listOf(
        Calc(listOf("gst", "tax", "जीएसटी", "ಜಿಎಸ್ಟಿ"), "GST Calculator", listOf(
            num("amount", "Amount", true), num("rate", "GST %"),
            out("gst", "GST", "amount * rate / 100", true), out("total", "Total with GST", "amount + gst", true))),
        Calc(listOf("emi", "loan", "instalment", "installment", "ईएमआई", "लोन", "ಸಾಲ"), "EMI Calculator", listOf(
            num("loan", "Loan amount", true), num("rate", "Interest % a year"), num("months", "Months"),
            out("emi", "EMI a month", "loan * (rate / 1200) * (1 + rate / 1200) ^ months / ((1 + rate / 1200) ^ months - 1)", true),
            out("paid", "Total paid", "emi * months", true), out("interest", "Interest paid", "paid - loan", true))),
        Calc(listOf("bmi", "body mass"), "BMI Calculator", listOf(
            num("weight", "Weight (kg)"), num("height", "Height (cm)"),
            out("bmi", "BMI", "weight / (height / 100) ^ 2"))),
        Calc(listOf("interest", "fd", "fixed deposit", "ब्याज", "ಬಡ್ಡಿ"), "Interest Calculator", listOf(
            num("amount", "Amount", true), num("rate", "Interest % a year"), num("years", "Years"),
            out("interest", "Interest", "amount * rate * years / 100", true), out("total", "Total", "amount + interest", true))),
        Calc(listOf("discount", "offer", "छूट", "ರಿಯಾಯಿತಿ"), "Discount Calculator", listOf(
            num("price", "Price", true), num("off", "Discount %"),
            out("saved", "You save", "price * off / 100", true), out("pay", "Price to pay", "price - saved", true))),
        Calc(listOf("margin", "profit", "markup", "मुनाफा", "ಲಾಭ"), "Profit Calculator", listOf(
            num("cost", "Cost price", true), num("sell", "Selling price", true),
            out("profit", "Profit", "sell - cost", true), out("margin", "Margin %", "profit / sell * 100"))),
        Calc(listOf("split", "bill", "tip", "share the bill"), "Bill Splitter", listOf(
            num("bill", "Bill", true), num("people", "People"), num("tip", "Tip %"),
            out("tipamt", "Tip", "bill * tip / 100", true), out("each", "Each pays", "(bill + tipamt) / people", true))),
        Calc(listOf("km", "kilometre", "kilometer", "kilometres", "kilometers", "miles", "mile"), "Km to Miles", listOf(
            num("km", "Kilometres"), out("miles", "Miles", "km * 0.621371"))),
        Calc(listOf("celsius", "fahrenheit", "temperature"), "Temperature Converter", listOf(
            num("c", "Celsius"), out("f", "Fahrenheit", "c * 9 / 5 + 32"))),
        Calc(listOf("kg", "pounds", "pound", "lbs", "weight converter"), "Kg to Pounds", listOf(
            num("kg", "Kg"), out("lb", "Pounds", "kg * 2.20462"))),
        Calc(listOf("percentage", "percent"), "Percentage Calculator", listOf(
            num("part", "Part"), num("whole", "Whole"), out("pct", "Percent", "part / whole * 100"))),
    ) }
    /**
     * "app to calculate the profit based on my expenses and after gst what profit will i get": sale and expenses in,
     * profit, its % on expenses, the GST due on it (GST on the sale less GST already paid on expenses) and what is left.
     */
    private val profitGst = Calc(emptyList(), "Profit & GST Calculator", listOf(
        num("amount", "Sale amount", true), num("expenses", "Expenses", true), num("rate", "GST %"),
        out("profit", "Profit", "amount - expenses", true), out("profit_pct", "Profit %", "profit / expenses * 100"),
        out("gst", "GST to pay", "pos(profit) * rate / 100", true), out("after", "Profit after GST", "profit - gst", true),
        out("after_pct", "Profit % after GST", "after / expenses * 100")))
    private val DEFAULT = arrayOf("default", "defaults", "by default", "pre fill", "prefill", "pre-fill", "pre filled", "starts at", "start at", "start with",
        "डिफ़ॉल्ट", "डिफॉल्ट", "पहले से", "ಡೀಫಾಲ್ಟ್", "ಮೊದಲೇ")

    /** "change gst percent to 12 percent default", "set default gst to 18", "जीएसटी परसेंट डिफ़ॉल्ट 18 करो", "no default for gst". */
    private fun defaultChange(plan: AppPlan, s: String): Result? {
        if (!has(s, *DEFAULT)) return null
        val hardClear = has(s, "no default", "remove default", "remove the default", "clear default", "clear the default", "without default", "delete default",
            "delete the default", "turn off default", "turn off the default", "हटा", "मिटा", "कोई डिफ़ॉल्ट नहीं", "कोई डिफॉल्ट नहीं", "ತೆಗೆ", "ಅಳಿಸಿ")
        // "off", "बंद", "ಬೇಡ" clear it too, except for a tick box, where they are the value to start at
        val softClear = has(s, "off", "बंद", "नहीं चाहिए", "ಆಫ್", "ಬೇಡ")
        val value = Regex("\\d+(?:\\.\\d+)?").find(s)?.value ?: spokenValue(s)
        val noise = setOf("set", "change", "make", "keep", "put", "the", "a", "default", "defaults", "value", "to", "as", "by", "be", "should", "always", "start", "starts",
            "with", "at", "of", "for", "it", "its", "is", "and", "in", "every", "each", "new", "entry", "entries", "please", "no", "remove", "clear", "without", "pre", "fill",
            "prefill", "filled", "column", "field", "करो", "कर", "दो", "रखो", "का", "की", "के", "को", "से", "पहले", "मान", "ಮಾಡಿ", "ಇಡಿ", "ಮೊದಲೇ", "ಡೀಫಾಲ್ಟ್",
            "off", "turn", "delete", "बंद", "हटाओ", "हटा", "हटाएं", "मिटाओ", "नहीं", "चाहिए", "कोई", "ಆಫ್", "ಬೇಡ", "ತೆಗೆ", "ತೆಗೆಯಿರಿ", "ತೆಗೆದುಹಾಕಿ", "ಅಳಿಸಿ").map { fold(it) }.toSet()
        val words = s.replace(Regex("\\d+(?:\\.\\d+)?"), " ").split(" ").filter { it.isNotBlank() && it !in noise && !has(it, *DEFAULT) && !isNumberWord(it) }
        val choiceWord = plan.columns.filter { it.type == FieldType.CHOICE }.firstNotNullOfOrNull { c -> c.options.firstOrNull { o -> has(s, o.lowercase(Locale.ROOT)) }?.let { c to it } }
        // a value is typed in, so a box to type in is meant: "default gst" is GST %, not the GST worked out from it
        val typedIn = plan.copy(columns = plan.columns.filter { it.formula == null })
        val col = findColumn(typedIn, words.distinct().joinToString(" "))?.takeIf { words.isNotEmpty() }
            ?: findColumn(plan, words.distinct().joinToString(" "))
            ?: findColumn(plan, words.distinct().filter { w -> choiceWord?.second?.lowercase(Locale.ROOT) != w }.joinToString(" "))
            ?: choiceWord?.first
            // "percent default 18": the one box for a percent
            ?: typedIn.columns.filter { it.name.contains('%') }.singleOrNull()?.takeIf { has(s, "percent", "%", "प्रतिशत", "परसेंट", "फीसदी", "ಶೇಕಡಾ", "ಶೇಕಡ", "ಪರ್ಸೆಂಟ್") }
            ?: return Declined("Say which column starts with a value, like: \"set GST % default to 18\". The columns are: ${plan.columns.joinToString { it.name }}.")
        if (col.formula != null) return Declined("${col.name} is worked out by itself, so it has no default.")
        if (hardClear || (softClear && col.type != FieldType.CHECK)) return Changed(plan.copy(columns = plan.columns.map { if (it.key == col.key) it.copy(default = null) else it }), listOf("${col.name} has no default now"))
        val v = when (col.type) {
            FieldType.NUMBER, FieldType.MONEY -> value
            FieldType.CHOICE -> col.options.firstOrNull { o -> has(s, o.lowercase(Locale.ROOT)) } ?: value?.takeIf { it in col.options }
            FieldType.CHECK -> if (has(s, "yes", "ticked", "checked", "on", "true", "हाँ", "ಹೌದು")) "yes" else if (has(s, "no", "off", "false", "नहीं", "ಇಲ್ಲ")) "no" else null
            FieldType.DATE -> if (has(s, "today", "आज", "ಇಂದು")) null else null
            else -> Regex("(?:default|to|as) (?:to |as )?(.+)$").find(s)?.groupValues?.get(1)?.split(" ")?.filter { it !in noise }?.joinToString(" ")?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.titlecase(Locale.ROOT) }
        } ?: return Declined("Say the value to start ${col.name} at, like: \"set ${col.name} default to 18\".")
        if (col.default == v) return Declined("${col.name} already starts at $v.")
        return Changed(plan.copy(columns = plan.columns.map { if (it.key == col.key) it.copy(default = v) else it }), listOf("${col.name} now starts at $v in each new entry"))
    }

    /**
     * "add gst", "add gst on expenses", "i want to see profit after gst": the GST is worked out from the amount it is on,
     * and after profit, what is left once it is paid.
     */
    private fun gstChange(plan: AppPlan, s: String): Result? {
        if (!has(s, *GST)) return null
        val removing = has(s, "remove", "delete", "drop", "take out", "get rid of", "hide", "हटाओ", "हटा दो", "निकालो", "ತೆಗೆದುಹಾಕಿ", "ತೆಗೆ", "ಅಳಿಸಿ")
        val asking = has(s, "add", "include", "show", "see", "want", "need", "calculate", "work out", "put", "जोड़ो", "जोड़ें", "जोड़ दो", "डालो", "चाहिए", "दिखाओ", "ಸೇರಿಸಿ", "ಬೇಕು", "ತೋರಿಸಿ")
        if (removing || !asking || has(s, "rename", "replace", "swap", "instead") || dropdownWords(s).contains("dropdown")) return null
        var p = plan
        val changes = mutableListOf<String>()
        fun insertInput(n: String, t: FieldType): Column {
            val c = Column(Column.keyFor(n, p.columns.map { it.key }), n, t)
            val at = p.columns.indexOfFirst { it.formula != null }.takeIf { it >= 0 } ?: p.columns.size
            p = p.copy(columns = p.columns.take(at) + c + p.columns.drop(at)); changes += "New column: $n (${t.label})"
            return c
        }
        fun addOut(n: String, f: String): Column {
            val c = Column(Column.keyFor(n, p.columns.map { it.key }), n, FieldType.MONEY, formula = f)
            p = p.copy(columns = p.columns + c); changes += "New column: $n, worked out by itself (${Formula.readable(p, c)})"
            return c
        }
        fun rate(): Column = p.columns.firstOrNull { it.formula == null && Regex("(?i)gst ?%|gst rate|tax ?%").containsMatchIn(it.name) } ?: insertInput("GST %", FieldType.NUMBER)
        // after profit: the profit first, then the GST on it and what is left
        if (has(s, *PROFIT) || has(s, "after gst", "gst ke baad", "जीएसटी के बाद", "ಜಿಎಸ್ಟಿ ನಂತರ")) {
            if (p.columns.any { it.formula != null && it.name.equals("Profit after GST", true) }) return Declined("${plan.name} already has a Profit after GST column.")
            var profit = p.columns.firstOrNull { it.formula != null && !Formula.isPercentName(it.name) && Regex("(?i)profit").containsMatchIn(it.name) }
            if (profit == null) {
                val r = change(p, "add profit") as? Changed ?: return null
                p = r.plan; changes += r.changes
                profit = p.columns.firstOrNull { it.formula != null && !Formula.isPercentName(it.name) && Regex("(?i)profit").containsMatchIn(it.name) } ?: return null
            }
            val rt = rate()
            val tax = addOut("GST to pay", "pos(${profit.key}) * ${rt.key} / 100")
            val after = addOut("Profit after GST", "${profit.key} - ${tax.key}")
            if (has(s, "percent", "%")) {
                val spent = p.columns.firstOrNull { it.formula == null && it.type == FieldType.MONEY && Regex("(?i)expense|cost").containsMatchIn(it.name) }
                if (spent != null) { val c = Column(Column.keyFor("Profit % after GST", p.columns.map { it.key }), "Profit % after GST", FieldType.NUMBER, formula = "${after.key} / ${spent.key} * 100"); p = p.copy(columns = p.columns + c); changes += "New column: Profit % after GST, worked out by itself (${Formula.readable(p, c)})" }
            }
            return Changed(p, changes)
        }
        // on what: "gst on expenses", "gst on the amount", else the first amount typed in
        val onWhat = Regex("(?:on|of|for|par|पर|ಮೇಲೆ) (?:the |my |each |every |all )?([\\p{L} ]+?)$").find(s.substringAfter("gst").trim().let { " $it" }.trim())?.groupValues?.get(1)?.trim()
        var base = onWhat?.let { w -> p.columns.firstOrNull { c -> c.type == FieldType.MONEY && c.formula == null && matchWords(c.name).any { h -> matchWords(w).any { sameWord(h, it) } } } }
            ?: (if (onWhat != null && has(onWhat, "expense", "expenses", "cost", "खर्च", "ಖರ್ಚು") && p.columns.none { it.name == "Spent on" }) insertInput(if (has(onWhat, "cost")) "Cost" else "Expenses", FieldType.MONEY) else null)
            ?: p.columns.firstOrNull { it.type == FieldType.MONEY && it.formula == null && !Regex("(?i)advance|balance").containsMatchIn(it.name) }
            ?: return Declined("${plan.name} has no amount to work GST out on. Say \"add amount\" first.")
        val gstName = if (p.columns.any { it.formula != null && it.name.equals("GST", true) }) "GST on ${base.name.lowercase(Locale.ROOT)}" else "GST"
        if (p.columns.any { it.formula != null && it.formula!!.contains(base.key) && it.name.startsWith("GST", true) }) return Declined("${plan.name} already works out the GST on ${base.name}.")
        val rt = rate()
        val g = addOut(gstName, "${base.key} * ${rt.key} / 100")
        val totalName = if (gstName == "GST") "Total with GST" else "${base.name} with GST"
        if (p.columns.none { it.name.equals(totalName, true) }) addOut(totalName, "${base.key} + ${g.key}")
        return Changed(p, changes)
    }

    /** "km to miles", "celsius to fahrenheit", "bill splitter": calculators even without the word. */
    private fun conversion(s: String): Calc? {
        if (has(s, *RECORDY) || has(s, "log", "trip", "trips")) return null
        if (has(s, "splitter", "split the bill", "split bill", "bill split", "share the bill", "bill sharing")) {
            // a list with a date or an item in it is a book of bills to keep, not a one-off sum: that is a register
            val listed = explicitFields(s)
            if (listed.size >= 3 && listed.any { it.second == FieldType.DATE || (it.second == FieldType.TEXT && it.options.isEmpty()) }) return null
            return calculators.first { it.name == "Bill Splitter" }
        }
        if (!Regex(" to | into |convert").containsMatchIn(" $s ")) return null
        return calculators.firstOrNull { c -> c.name in setOf("Km to Miles", "Temperature Converter", "Kg to Pounds") && has(s, *c.words.toTypedArray()) }
    }

    private val basicCalculator = Calc(emptyList(), "Calculator", listOf(
        num("a", "First number"), num("b", "Second number"),
        out("sum", "Added", "a + b"), out("diff", "Taken away", "a - b"), out("prod", "Multiplied", "a * b"), out("quot", "Divided", "a / b")))

    /** "5 minutes", "90 seconds", "1 hour 30 minutes", "पांच मिनट" is left for later: digits are what the recogniser gives. */
    internal fun secondsIn(s: String): Int {
        var total = 0
        Regex("(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|घंटे|घंटा|ಗಂಟೆ|minutes?|mins?|मिनट|ನಿಮಿಷ|seconds?|secs?|सेकंड|ಸೆಕೆಂಡ್)").findAll(s).forEach { m ->
            val n = m.groupValues[1].toDouble()
            val u = m.groupValues[2]
            total += when {
                u.startsWith("h") || u.startsWith("घं") || u.startsWith("ಗಂ") -> (n * 3600).toInt()
                u.startsWith("m") || u.startsWith("मि") || u.startsWith("ನಿ") -> (n * 60).toInt()
                else -> n.toInt()
            }
        }
        return total.coerceAtMost(24 * 3600)
    }

    /** What the person wants to count: "count push ups and squats" → Push Ups, Squats. */
    private fun countedThings(s: String): List<String> {
        val m = Regex("(?:count(?:ing)?|counter for|tally (?:of|for)?|counter of|clicker for)\\s+(?:the |my |of )?(.+)$").find(s) ?: return emptyList()
        return m.groupValues[1].split(Regex(",| and |&| और | ಮತ್ತು ")).map { it.trim() }
            .map { p -> p.split(" ").filter { it.isNotBlank() && it !in fillerWords && it !in setOf("app", "counter", "tally", "a", "an", "the", "with", "for", "me") }.take(3).joinToString(" ") }
            .filter { it.isNotBlank() && it.length > 1 }.take(4)
            .map { p -> p.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } } }
    }

    internal fun toolFor(s: String, request: String): Result? {
        val goods = has(s, *GOODS) || has(s, *SELLY) && has(s, *STOCKY)
        val asName = explicitName(request)
        // "के हिसाब से" / "ke hisaab se" means "based on", not a ledger (हिसाब)
        val plain = s.replace(Regex(fold("(?:के|की|का|ke|ki|ka) (?:हिसाब|hisaab|hisab|hisaap)(?: से| se)?")), " ")
        // Profit with GST, not a shop register: one calculator that does both, never just one of them
        if (!goods && has(s, *PROFIT) && has(s, *GST) && (!has(plain, *RECORDY) || has(s, *CALCULATOR)) && !has(s, *TIMER, *COUNTER, *QUIZ, *CHECKLIST)) {
            val plan = AppPlan(name = asName ?: profitGst.name, kind = AppPlan.KIND_CALCULATOR, columns = profitGst.cols)
            return Built(plan, listOf("Kind of app: Calculator",
                "Worked out by itself: {}".replace("{}", profitGst.cols.filter { it.formula != null }.joinToString { it.name })))
        }
        when {
            // a quiz and a checklist are lists of their own: questions, and things to tick
            has(s, *QUIZ) -> {
                val about = Regex("(?:quiz|flashcards?|flash cards?|questions?|vocabulary)\\s+(?:for|on|about|of)\\s+(?:my |the )?(.+)$").find(s)
                    ?.groupValues?.get(1)?.split(" ")?.filter { it !in fillerWords }?.take(3)?.joinToString(" ")?.takeIf { it.isNotBlank() }
                val name = asName ?: about?.let { titleCase(it.split(" ")) + " Quiz" } ?: "Quiz"
                val plan = AppPlan(name = name, kind = AppPlan.KIND_QUIZ, columns = listOf(
                    Column("question", "Question", FieldType.TEXT, required = true), Column("answer", "Answer", FieldType.TEXT, required = true)))
                return Built(plan, listOf("Kind of app: Quiz", "Write questions and answers, then practise them with a score"))
            }
            has(s, *CHECKLIST) || (has(s, *DAILY) && has(s, "tasks", "things to do", "jobs", "काम", "ಕೆಲಸ") && !has(s, "habit", "habits", "streak")) -> {
                val daily = has(s, *DAILY)
                val about = Regex("(?:checklist|check list|tick list|tasks|jobs)\\s+(?:for|of|before|after)\\s+(?:my |the |our )?(.+)$").find(s)
                    ?.groupValues?.get(1)?.split(" ")?.filter { it.isNotBlank() && it !in fillerWords && it !in setOf("daily", "every", "day", "morning", "each") }
                    ?.take(3)?.joinToString(" ")?.takeIf { it.isNotBlank() }
                val name = asName ?: about?.let { titleCase(it.split(" ")) + " Checklist" } ?: if (daily) "Daily Checklist" else "Checklist"
                val plan = AppPlan(name = name, kind = AppPlan.KIND_CHECKLIST, daily = daily, columns = listOf(
                    Column("task", "Task", FieldType.TEXT, required = true), Column("done", "Done", FieldType.CHECK)))
                return Built(plan, listOfNotNull("Kind of app: Checklist", if (daily) "Ticks clear every morning, the list stays" else null))
            }
            goods || has(s, *RECORDY) && !has(s, *TIMER) && !has(s, *CALCULATOR) -> return null
            has(s, *TIMER) -> {
                val secs = secondsIn(s)
                val name = asName ?: if (secs > 0) "${Values.clock(secs)} Timer" else "Stopwatch"
                val plan = AppPlan(name = name, kind = AppPlan.KIND_TIMER, seconds = secs, columns = listOf(
                    Column("what", "What", FieldType.TEXT), Column("time", "Time", FieldType.TEXT), Column("date", "Date", FieldType.DATE)))
                return Built(plan, listOf("Kind of app: " + if (secs > 0) "Countdown timer, ${Values.clock(secs)}" else "Stopwatch", "Times you keep are saved below"))
            }
            has(s, *COUNTER) -> {
                val things = countedThings(s).ifEmpty { listOf("Count") }
                val cols = things.map { Column(Column.keyFor(it, emptyList()), it, FieldType.NUMBER) }.distinctBy { it.key } +
                    Column("date", "Date", FieldType.DATE)
                val name = asName ?: when { things == listOf("Count") -> "Counter"; things.size == 2 -> "${things[0]} & ${things[1]} Counter"; else -> "${things.first()} Counter" }
                val plan = AppPlan(name = name, kind = AppPlan.KIND_COUNTER, columns = cols)
                return Built(plan, listOf("Kind of app: Counter", "Counts: ${things.joinToString()}", "Counts you keep are saved below"))
            }
            has(s, *CALCULATOR) || calculators.any { c -> has(s, "${c.words.first()} calculator") } || conversion(s) != null -> {
                val c0 = conversion(s) ?: calculators.firstOrNull { c -> has(s, *c.words.toTypedArray()) } ?: basicCalculator
                // "profit percent calculator based on my expenses": the % is on what was spent
                val c = if (c0.name == "Profit Calculator" && basisOf(s)?.let { Regex("expen|cost|spen|invest|purchase|buying").containsMatchIn(it) } == true)
                    Calc(c0.words, c0.name, listOf(num("cost", if (Regex("expen|spen").containsMatchIn(basisOf(s)!!)) "Expenses" else "Cost price", true), num("sell", "Selling price", true),
                        out("profit", "Profit", "sell - cost", true), out("margin", "Profit %", "profit / cost * 100")))
                else c0
                val plan = AppPlan(name = asName ?: c.name, kind = AppPlan.KIND_CALCULATOR, columns = c.cols)
                return Built(plan, listOf("Kind of app: Calculator",
                    "Worked out by itself: {}".replace("{}", c.cols.filter { it.formula != null }.joinToString { it.name })))
            }
        }
        return null
    }

    // ---------- calculated columns ----------

    private val CALC = arrayOf("profit", "loss", "percentage", "percent", "margin", "remaining", "left over", "pending", "balance",
        "मुनाफा", "मुनाफ़ा", "नुकसान", "प्रतिशत", "बचा", "बाकी", "ಲಾಭ", "ನಷ್ಟ", "ಶೇಕಡಾ", "ಉಳಿದ")
    private val GST = arrayOf("gst", "g.s.t", "goods and services tax", "जीएसटी", "ಜಿಎಸ್ಟಿ")

    /** The kinds of goods a request names, in the order said: "shirts ... t-shirts" → Shirt, T-shirt. */
    internal fun goodsNamed(s: String): List<String> {
        val names = listOf(
            "T-shirt" to "t[- ]?shirts?|tees?", "Shirt" to "shirts?", "Jeans" to "jeans", "Pant" to "pants|trousers", "Short" to "shorts",
            "Saree" to "sarees?|saris?", "Kurta" to "kurtas?", "Dress" to "dress(?:es)?", "Shoes" to "shoes", "Chappal" to "chappals?|slippers?")
        val found = mutableListOf<Pair<Int, String>>()
        var rest = s.lowercase(Locale.ROOT)
        names.forEach { (name, pattern) ->
            val r = Regex("(?<![\\p{L}-])(?:$pattern)(?![\\p{L}])")
            r.find(rest)?.let { m -> found += m.range.first to name; rest = r.replace(rest) { " ".repeat(it.value.length) } }
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    private val PROFIT = arrayOf("profit", "loss", "margin", "मुनाफा", "मुनाफ़ा", "नुकसान", "ಲಾಭ", "ನಷ್ಟ")
    private val STOCKY = arrayOf("sold", "sell", "selling", "stock", "remaining", "count", "pieces", "items", "shirts", "t-shirts",
        "बिक", "बेच", "स्टॉक", "माल", "ಮಾರಾಟ", "ಸ್ಟಾಕ್")
    /** Things a shop keeps in stock: with any word about selling, the register is stock with profit. */
    private val GOODS = arrayOf("shirt", "shirts", "t-shirt", "t-shirts", "tshirt", "tshirts", "t shirt", "t shirts", "tee", "tees",
        "shorts", "clothes", "cloth", "clothing", "garments", "garment", "jeans", "pants", "trousers", "saree", "sarees", "sari",
        "kurta", "kurtas", "dress", "dresses", "shoes", "chappals", "slippers", "products", "goods", "inventory", "stock", "kapde",
        "कपड़े", "कपडे", "शर्ट", "टी-शर्ट", "साड़ी", "जूते", "माल", "स्टॉक", "ಬಟ್ಟೆ", "ಶರ್ಟ್", "ಸೀರೆ", "ಸ್ಟಾಕ್")
    private val SELLY = arrayOf("sold", "sell", "sells", "selling", "sale", "sales", "remaining", "left", "count", "how many",
        "profit", "loss", "margin", "बिक", "बेच", "बचा", "बचे", "मुनाफा", "ಮಾರಾಟ", "ಉಳಿದ", "ಲಾಭ")
    private val calculatorWords = Regex("(?:an? )?(?:integrated |built in |inbuilt |in built )?calculators?|कैलकुलेटर|ಕ್ಯಾಲ್ಕುಲೇಟರ್")

    /** "a calculator for profit percentage" in a register means worked-out columns, not a calculator app. */
    private fun withoutCalculator(s: String): String =
        if (has(s, *CALC) || has(s, *GOODS)) s.replace(calculatorWords, " ").replace(Regex("\\s+"), " ").trim() else s

    /**
     * Stock with profit ("t-shirts count, how many sold, how many remaining, expenses, loss and profit percentage") becomes
     * a register whose Remaining, Profit / Loss and Profit % work themselves out. Otherwise each calculation asked for
     * (remaining, profit, pending, percentage) is added when the columns it needs are there.
     */
    private fun withCalculations(s0: String, cols: List<Column>, understood: MutableList<String>, asked: Set<String> = emptySet()): List<Column> {
        // "weight loss", "hair loss": nothing to work out
        val s = s0.replace(Regex("\\b(weight|fat|hair|wait) loss\\b"), "$1")
        // a tailor stitches the customer's own shirt: clothes there are orders, not stock
        val tailoring = has(s, "tailor", "tailoring", "tailors", "stitch", "stitching", "stitched", "silai", "darzi", "boutique", "alteration",
            "measurement", "measurements", "laundry", "dhobi", "dry clean", "dry cleaning", "ironing", "washing", "धोबी", "लॉन्ड्री", "ಲಾಂಡ್ರಿ", "सिलाई", "दर्जी", "टेलर", "नाप", "ಟೈಲರ್", "ಟೈಲರಿಂಗ್", "ಹೊಲಿಗೆ", "ಅಳತೆ")
        val stockProfit = !tailoring && ((has(s, *PROFIT) && has(s, *STOCKY)) || (has(s, *GOODS) && has(s, *SELLY)))
        if (!stockProfit && !has(s, *CALC)) return cols
        val out = mutableListOf<Column>()
        fun add(n: String, t: FieldType, f: String? = null): Column =
            Column(Column.keyFor(n, out.map { it.key }), n, t, required = out.isEmpty(), formula = f).also { out += it }
        if (stockProfit) {
            val title = cols.firstOrNull { it.type == FieldType.TEXT }?.name?.takeIf { it !in setOf("Name", "Spent on", "Paid to", "Note", "Notes", "Details") } ?: "Item"
            // "shirts I sold and t-shirts unsold": two kinds of goods named, so the item is picked, not typed
            val kinds = goodsNamed(s)
            if (kinds.size >= 2) {
                out += Column(Column.keyFor(title, emptyList()), title, FieldType.CHOICE, required = true, options = kinds)
                understood += "$title is a dropdown: ${kinds.joinToString()}"
            } else add(title, T)
            val stockish = Regex("(?i)^(name|item|items|product|quantity|qty|stock|sold|remaining|cost price|selling price|price|expenses?|profit.*|loss|gst.*|amount|total|date|measurements)$")
            cols.filter { it.name != title && it.formula == null && it.name in asked && !stockish.matches(it.name) }.forEach { c ->
                out += c.copy(key = Column.keyFor(c.name, out.map { it.key }), required = false); understood += "Column asked for: ${c.name}"
            }
            // "made, sold, wasted": what was made (baked, produced) is the stock that came in, and what was wasted leaves it too
            val madeAsked = "Made" in asked
            // a person who lists their own price columns is counting them: nothing more than what was said.
            // "t-shirts sold remaining and the loss" gets the whole register, expenses and profit % included.
            val listed = madeAsked || "Cost price" in asked || "Selling price" in asked
            val wastedAsked = "Wasted" in asked
            out.removeAll { it.name == "Made" || it.name == "Wasted" }
            val stock = add(if (madeAsked) "Made" else "Stock", N); val sold = add("Sold", N)
            val wasted = if (wastedAsked) add("Wasted", N) else null
            add("Remaining", N, "${stock.key} - ${sold.key}" + (wasted?.let { " - ${it.key}" } ?: ""))
            if (lowStockAsked(s)) { add("Reorder at", N); understood += "Warns you when Remaining falls to Reorder at" }
            val cost = add("Cost price", M); val sell = add("Selling price", M)
            // with the columns listed, expenses only when said: a bare "profit" is what the goods sold for less what they cost
            val exp = if (!listed || has(s, "expense", "expenses", "expenditure", "kharcha", "kharch", "overheads", "खर्च", "खर्चा", "ಖರ್ಚು", "ವೆಚ್ಚ")) add("Expenses", M) else null
            val spent = listOfNotNull(wasted?.let { "${it.key} * ${cost.key}" }, exp?.key)
            val pl = add("Profit / Loss", M, "${sold.key} * (${sell.key} - ${cost.key})" + spent.joinToString("") { " - $it" })
            // with the columns listed, Profit % only when a percentage was asked for: "profit" alone is one column
            if (!listed || has(s, "percentage", "percent", "%", "margin", "margins", "प्रतिशत", "फीसदी", "ಶೇಕಡಾ", "ಶೇಕಡ"))
                add("Profit %", N, "${pl.key} / (${sold.key} * ${cost.key}" + listOfNotNull(wasted?.let { "${it.key} * ${cost.key}" }, exp?.key).joinToString("") { " + $it" } + ") * 100")
            // "a GST calculator for the GST of profit": the rate is typed, the tax and what is left work themselves out
            if (has(s, *GST)) {
                val rate = add("GST %", N)
                val tax = add("GST on profit", M, "pos(${pl.key}) * ${rate.key} / 100")
                add("Profit after GST", M, "${pl.key} - ${tax.key}")
            }
            add("Date", D)
            understood += "Kind of app: Stock & Profit"
            out.filter { it.formula != null }.forEach { understood += "Worked out by itself: ${it.name}" }
            return out
        }
        out += cols
        // "sales with gst and profit": profit is never a blank box. What comes in less what was spent, and with GST
        // the tax due on it and what is left, with the boxes it needs added when they aren't there.
        if (has(s, *PROFIT) && Formula.guess("Profit", out) == null) {
            out.removeAll { it.formula == null && matchWords(it.name) == listOf("profit") }
            // in an expenses list the Amount is what was spent, so what came in is its own box
            if (out.any { it.name == "Spent on" }) {
                out.removeAll { it.formula == null && it.name == "Expenses" }
                out.indexOfFirst { it.name == "Amount" && it.formula == null }.takeIf { it >= 0 }?.let { i -> out[i] = out[i].copy(name = "Expenses") }
                out.indexOfFirst { it.name == "Spent on" }.let { i -> out[i] = out[i].copy(name = "Details") }
                if (out.none { Regex("(?i)income|sale|earned").containsMatchIn(it.name) }) add("Income", M)
            }
            val earned = out.firstOrNull { it.formula == null && it.type == M && Regex("(?i)income|sale|amount|price|total|fee").containsMatchIn(it.name) && !Regex("(?i)expense|cost").containsMatchIn(it.name) } ?: add("Sale amount", M)
            val exp = out.firstOrNull { it.formula == null && it.type == M && Regex("(?i)expense|cost|spent").containsMatchIn(it.name) } ?: add("Expenses", M)
            add("Profit", M, "${earned.key} - ${exp.key}")
        }
        val profitCol = out.firstOrNull { it.formula != null && matchWords(it.name) == listOf("profit") }
        if (has(s, *GST) && profitCol != null && out.none { it.name.equals("Profit after GST", true) }) {
            out.removeAll { it.formula == null && matchWords(it.name) == listOf("gst") }
            val rate = add("GST %", N)
            val tax = add("GST to pay", M, "pos(${profitCol.key}) * ${rate.key} / 100")
            add("Profit after GST", M, "${profitCol.key} - ${tax.key}")
            understood += "Worked out by itself: GST to pay"; understood += "Worked out by itself: Profit after GST"
        }
        val asks = listOf(
            arrayOf("remaining", "left over", "बचा", "ಉಳಿದ") to ("Remaining" to N),
            PROFIT to ("Profit" to M),
            arrayOf("percentage", "percent", "प्रतिशत", "ಶೇಕಡಾ") to ("Profit %" to N),
            arrayOf("pending", "balance", "बाकी") to ("Pending" to M),
        )
        asks.forEach { (words, nt) ->
            if (!has(s, *words)) return@forEach
            val f = Formula.guess(nt.first, out) ?: return@forEach
            val i = out.indexOfFirst { it.name.equals(nt.first, true) || matchWords(it.name) == matchWords(nt.first) || (nt.first == "Pending" && it.name.equals("Balance", true)) }
            if (i >= 0) out[i] = out[i].copy(name = if (out[i].name.equals("Balance", true)) out[i].name else nt.first, type = nt.second, formula = f, required = false)
            else add(nt.first, nt.second, f)
            understood += "Worked out by itself: ${nt.first}"
        }
        // the date stays last when worked-out columns were added after it
        if (out == cols) return out
        val dates = out.filter { it.type == D && it.formula == null && it.name == "Date" }
        return out.filterNot { it in dates } + dates
    }

    /**
     * What a register adds up by itself: Total = Quantity × Price, Total pay = Days × Daily wage, and with GST asked for,
     * the GST on the amount and the total with it. A column asked for is never left a blank box.
     */
    private fun withSums(s: String, cols: List<Column>, understood: MutableList<String>, said: Set<String> = emptySet()): List<Column> {
        val out = cols.toMutableList()
        fun add(n: String, t: FieldType, f: String? = null): Column =
            Column(Column.keyFor(n, out.map { it.key }), n, t, formula = f).also { out += it }
        fun input(vararg rx: String) = out.firstOrNull { c -> c.formula == null && (c.type == M || c.type == N) && rx.any { Regex("(?i)\\b$it").containsMatchIn(c.name) } }
        if (out.none { it.formula != null } && out.any { it.formula == null && it.type == N && it.name in said && Regex("(?i)\\bsold\\b").containsMatchIn(it.name) } &&
            out.none { it.name.equals("Stock", true) || it.name.equals("Remaining", true) }) out.removeAll { it.formula == null && it.name == "Quantity" && it.name !in said }
        val qty = input("quantity", "qty", "pieces", "litres", "kg", "meals", "clothes", "sold")?.takeIf { it.type == N }
        val price = input("price", "rate")?.takeIf { it.type == M }
        if (qty != null && price != null) {
            val asked = out.firstOrNull { it.formula == null && it.name.equals("Total", true) }
            val amount = out.firstOrNull { it.formula == null && it.name.equals("Amount", true) }
            val t = asked ?: amount
            if (t != null) {
                val i = out.indexOf(t)
                // "amount auto": the Amount said keeps its name
                val keep = asked == null && t.name in said
                out[i] = t.copy(name = if (keep) t.name else "Total", type = M, formula = "${qty.key} * ${price.key}", required = false)
                if (asked != null && amount != null) out.remove(amount)
                // price before the total it makes
                val pi = out.indexOf(price); val ti = out.indexOfFirst { it.formula == "${qty.key} * ${price.key}" }
                if (pi > ti) { out.removeAt(pi); out.add(ti, price) }
                understood += "Worked out by itself: ${out[out.indexOfFirst { it.formula == "${qty.key} * ${price.key}" }].name}"
            }
        }
        // "item, amount, number of people, share per person": each one's share
        val share = out.indexOfFirst { it.formula == null && Regex("(?i)^(share|each|per person|share per person|each pays|share person)$").matches(it.name) }
        val heads = out.firstOrNull { it.formula == null && it.type == N && Regex("(?i)people|persons|members|friends|guests").containsMatchIn(it.name) }
        val whole0 = out.firstOrNull { it.formula == null && it.type == M && Regex("(?i)^(amount|total|bill|cost|price)$").matches(it.name) }
        if (share >= 0 && heads != null && whole0 != null) {
            out[share] = out[share].copy(name = "Share per person", type = M, formula = "${whole0.key} / ${heads.key}", required = false)
            understood += "Worked out by itself: Share per person"
        } else if (share < 0 && heads != null && whole0 != null && has(s, "split", "splitting", "share the bill", "divide", "divided", "बाँट", "बांट", "ಹಂಚ")) {
            // a bill split among people: each one's share is the point, even when it was not named
            out += Column(Column.keyFor("Share per person", out.map { it.key }), "Share per person", M, formula = "${whole0.key} / ${heads.key}")
            understood += "Worked out by itself: Share per person"
        }
        // "morning litres, evening litres, total": the total adds them; marks in each subject add up, and the percentage follows
        val tot = out.indexOfFirst { it.formula == null && Regex("(?i)^total( \\w+)?$").matches(it.name) && it.name.lowercase(Locale.ROOT) !in setOf("total pay", "total salary", "total wages", "total bill", "total cost", "total price") }
        if (tot >= 0 && price == null) {
            val subjects = out.filter { it.formula == null && it.type == N && it.name.lowercase(Locale.ROOT) in SUBJECTS }
            val bySuffix = out.filter { it.formula == null && it.type == N && it.name.contains(' ') }.groupBy { it.name.substringAfterLast(' ').lowercase(Locale.ROOT) }
                .values.firstOrNull { it.size >= 2 }
            val parts = subjects.takeIf { it.size >= 2 } ?: bySuffix
            if (parts != null) {
                val unit = parts.first().name.substringAfterLast(' ').takeIf { subjects.size < 2 }
                out[tot] = out[tot].copy(name = if (unit != null) "Total ${unit.lowercase(Locale.ROOT)}" else "Total", type = N, formula = parts.joinToString(" + ") { it.key }, required = false)
                if (unit != null) out.removeAll { it.formula == null && it.name == "Quantity" }
                understood += "Worked out by itself: ${out.first { it.formula == parts.joinToString(" + ") { p -> p.key } }.name}"
                if (subjects.size >= 2 && has(s, "percentage", "percent", "%")) {
                    out.removeAll { it.formula == null && it.name.lowercase(Locale.ROOT) in setOf("percentage", "percent") }
                    val t = out.first { it.formula == parts.joinToString(" + ") { p -> p.key } }
                    add("Percentage", N, "${t.key} / ${subjects.size}")
                    understood += "Worked out by itself: Percentage (each subject out of 100)"
                }
            }
        }
        // "price, advance, balance": what is still to come is the whole less what was paid
        val bal = out.indexOfFirst { it.formula == null && it.type == M && Regex("(?i)^(balance|pending|due amount|pending amount)$").matches(it.name) }
        if (bal >= 0) {
            val paidIn = out.firstOrNull { it.formula == null && it.type == M && Regex("(?i)^(advance|amount paid|paid amount|paid)$").matches(it.name) }
            val whole = out.firstOrNull { it.formula == null && it.type == M && Regex("(?i)^(price|total|charge|charges|amount|amount given|fee|fees|bill|cost|rent)$").matches(it.name) }
                ?: out.firstOrNull { it.formula != null && it.type == M && it.name == "Total" }
            if (paidIn != null && whole != null) {
                out[bal] = out[bal].copy(formula = "${whole.key} - ${paidIn.key}", required = false)
                understood += "Worked out by itself: ${out[bal].name}"
            }
        }
        val days = input("days")?.takeIf { it.type == N }
        val wage = input("daily wage", "wage")?.takeIf { it.type == M }
        if (days != null && wage != null && out.none { it.formula != null && it.name.contains("pay", true) }) {
            val asked = out.indexOfFirst { it.formula == null && Regex("(?i)^(total( pay| salary| wages?)?|pay|salary|wages)$").matches(it.name) }
            if (asked >= 0) out[asked] = out[asked].copy(name = "Total pay", type = M, formula = "${days.key} * ${wage.key}", required = false)
            else add("Total pay", M, "${days.key} * ${wage.key}")
            understood += "Worked out by itself: Total pay"
        }
        // "expenses with gst": the GST on each amount, and the total with it
        if (has(s, *GST) && out.none { it.formula != null && it.name.contains("GST") }) {
            out.removeAll { it.formula == null && it.type != N && matchWords(it.name).contains("gst") }
            val base = out.firstOrNull { it.formula != null && it.type == M && it.name == "Total" }
                ?: out.firstOrNull { it.formula == null && it.type == M && !Regex("(?i)advance|balance|paid").containsMatchIn(it.name) }
            if (base != null) {
                val rate = out.firstOrNull { it.name == "GST %" } ?: add("GST %", N)
                val gst = add("GST", M, "${base.key} * ${rate.key} / 100")
                add("Total with GST", M, "${base.key} + ${gst.key}")
                understood += "Worked out by itself: GST, Total with GST"
            }
        }
        if (out == cols) return out
        val dates = out.filter { it.type == D && it.formula == null && it.name == "Date" }
        return out.filterNot { it in dates } + dates
    }

    /** "remind me when stock is low", "alert when it runs out": a level to warn at, not a date. */
    private fun lowStockAsked(s: String) = has(s, *REMIND) && has(s, "low", "runs out", "run out", "running out", "finish", "finishes", "over", "khatam", "kam",
        "खत्म", "ख़त्म", "कम", "ಖಾಲಿ", "ಕಡಿಮೆ") && has(s, *STOCKY)

    private val PLACES = listOf("pet clinic", "vet clinic", "dental clinic", "gym", "hostel", "hospital", "library", "coaching",
        "tiffin", "mess", "temple", "ngo", "pg", "farm", "garage", "school", "college")
    /** Trades named in one word: "my bakery" is a Bakery, as "my clothing shop" is a Clothing Shop. */
    private val SOLO_TRADES = mapOf("bakery" to "bakery", "bakeries" to "bakery", "pharmacy" to "pharmacy", "cafe" to "cafe", "canteen" to "canteen",
        "restaurant" to "restaurant", "dhaba" to "dhaba", "dairy" to "dairy", "boutique" to "boutique", "nursery" to "nursery")
    private val SOLO_TRADE = Regex("\\b(${SOLO_TRADES.keys.joinToString("|")})\\b")
    private val TRADE = Regex("((?:[\\p{L}-]+ ){1,2})(shop|store|stall|business|showroom|agency|mart|outlet|godown|counter)\\b")
    /** The trade a request names: "my clothing shop" → "Clothing Shop", "kirana dukaan" → "Kirana Shop". */
    private fun tradeOf(s: String): String? {
        val m = TRADE.find(s) ?: return SOLO_TRADE.find(s)?.let { titleCase(listOf(it.groupValues[1].let { w -> SOLO_TRADES[w] ?: w })) }
        val ws = m.groupValues[1].trim().split(" ").filter { it !in intentWords && it !in fillerWords && it.none { c -> isIndic(c) } && it !in setOf("ki", "ka", "ke", "own", "new", "small", "big", "local") }
        if (ws.isEmpty()) return null
        // "t-shirts shop" is a T-shirt Shop; "clothes", "glasses" stay
        return titleCase(ws.map { w -> if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("es")) w.dropLast(1) else w } + m.groupValues[2])
    }
    /** The app's name with its trade: "Clothing Shop Stock", "Kirana Shop Credit Book"; null when the kind of app already says it. */
    private fun tradeName(trade: String, kind: String?): String? = when (kind) {
        "Stock & Profit", "Stock List" -> "$trade Stock"
        "Credit Book", "Sales", "Purchases", "Accounts", "Expenses", "Orders" -> "$trade $kind"
        // a sweet shop's orders are not cake orders; a bakery's are
        "Cake Orders" -> if (trade.endsWith(" Shop")) "$trade Orders" else null
        else -> null
    }

    /** Template name, unless the person's own words name it better ("flower shop" stays, "orders" doesn't). */
    private fun nameFor(t: Template, subject: List<String>): String {
        if (subject.isEmpty() || subject.size > 3 || subject.any { w -> w.any { isIndic(it) } }) return t.name
        val own = titleCase(subject)
        val generic = genericTemplates + setOf("Plant Care")
        return if (t.name in generic) own else t.name
    }

    /** A column asked for by name: what it is called, its kind, and the choices when it is a dropdown. */
    data class Field(val first: String, val second: FieldType, val options: List<String> = emptyList(), val kind: String = first, val naming: Boolean = false)

    private fun explicitFields(s: String): List<Field> {
        kannadaWith.find(s)?.let { k ->
            val known = listedFields(k.groupValues[1], s)
            if (known.isNotEmpty()) return known
        }
        // Hindi names the column before the postposition: "फोन नंबर के साथ", "बाकी पैसे वाला".
        val hindiBefore = hindiWith.find(s)?.let { h -> listedFields(h.groupValues[1].split(Regex(fold("(?:^|\\s)(?:बनाओ|बनाइए|बनाएं|बनाएँ|बना दो|लिए|ऐप|एप)(?=\\s|$)"))).last(), s) }.orEmpty()
        val m = Regex(fold("(?:with|having|columns?|fields?|containing|including|jisme|jismein|jisme mein|jis me|jisame|जिसमें|जिसमे|साथ में)\\s+(.+)$")).find(s)
        // "where I can write customer name, phone, items and amount": only the boxes it knows, so a sentence never becomes columns
        if (m == null) Regex("(?:where|in which|so) i (?:can|will|want to|need to) (?:write|note|enter|record|keep|add|put|store|save|track)(?: down)?\\s+(.+)$").find(s)?.let { w ->
            val known = listedFields(featureCut(w.groupValues[1]), s, knownOnly = true)
            if (known.size >= 2) return (hindiBefore + known).distinctBy { it.first.lowercase(Locale.ROOT) }
        }
        if (m == null) return hindiBefore
        return (hindiBefore + listedFields(featureCut(m.groupValues[1]), s)).distinctBy { it.first.lowercase(Locale.ROOT) }
    }

    private fun featureCut(t: String): String {
        var tail = t
        // stop at feature words
        tail = tail.split(Regex(fold("\\b(remind\\w*|remaind\\w*|remainder\\w*|remined|alert\\w*|notif\\w*|similar|previous(?!\\s+(?:reading|readings|meter|balance|stock|count|km|odometer|due|dues))\\w*|last time|nfc|tag|lock|fingerprint|and lock|that|which|so that|when)\\b|याद|लॉक|ನೆನಪ"))).first()
        // "bill at 8 rupees per unit": a rate for the sum, not columns named "At" and "Amount"
        tail = tail.replace(Regex("(?:\\b(?:at|@|of)\\s*)?(?:₹|\\brs\\.? ?)?\\b\\d+(?:\\.\\d+)?\\s*(?:rupees?|rs|₹)?\\s*(?:per|a|an|each|/)\\s*(?:unit|meal|day|kg|kilo|piece|item|plate|can|litre|liter|hour|month)s?\\b"), " ")
        return tail
    }

    private data class Phrase(val toks: List<String>, val name: String, val type: FieldType, val kind: String = name, val spoken: Boolean = false)
    private val phrases by lazy {
        fieldWords.flatMap { fw -> fw.words.map { w -> Phrase(fold(w.lowercase(Locale.ROOT)).split(" ").filter { it.isNotBlank() }, fw.name, fw.type, fw.kind, fw.spoken) } }
            .sortedByDescending { it.toks.size }
    }
    private fun tokIs(tok: String, want: String): Boolean = when {
        want.any { isKannada(it) } -> tok == want || tok.startsWith(kannadaStem(want))
        want.any { isDevanagari(it) } -> tok == want
        else -> tok == want || tok == want + "s" || tok == want + "es"
    }
    private fun phraseAt(toks: List<String>, i: Int): Phrase? =
        phrases.firstOrNull { p -> i + p.toks.size <= toks.size && p.toks.indices.all { j -> tokIs(toks[i + j], p.toks[j]) } }

    // asked to be worked out, not typed: the sums add these themselves
    private val WORKED_OUT = setOf("profit", "profits", "loss", "gst", "margin", "tax", "percent", "%", "मुनाफा", "मुनाफ़ा", "लाभ", "जीएसटी", "ಲಾಭ", "ಜಿಎಸ್ಟಿ").map { fold(it) }.toSet()
    private val LIST_AND = setOf("and", "aur", "और", "ಮತ್ತು", "&", "also", "plus").map { fold(it) }.toSet()
    private val LIST_FILLER = (fillerWords + setOf("ho", "hai", "hon", "chahiye", "rakho", "banao", "हो", "हों", "होना", "है", "हैं", "चाहिए", "रखो", "बनाओ", "वाला", "वाली",
        "ಇರಲಿ", "ಬೇಕು", "ಇರುವ", "ಮಾಡಿ", "etc", "ka", "ki", "ke", "ho", "wale", "wala", "wali", "rakhne", "rakhna", "mein", "auto", "automatic", "automatically", "calculated", "calculate", "column", "columns", "field", "fields", "in", "also", "need", "want", "where", "i", "keep", "put", "add", "of", "to", "each", "every", "per", "like", "as", "option", "options", "choices", "choice", "between", "from", "को", "ಗೆ").map { fold(it) }).toSet()
    // said before a column only to say whose or which: "student name", "monthly fee", "cake flavour"
    private val LIST_MODIFIER = (owners + setOf("student", "students", "worker", "workers", "employee", "staff", "labour", "labourer", "patient", "member", "kid", "child",
        "monthly", "daily", "weekly", "yearly", "per", "contact", "full", "mobile", "whatsapp", "total")).map { fold(it) }.toSet()
    private val PRICE_QUALIFIER = setOf("cost", "selling", "sale", "buying", "purchase", "wholesale", "retail", "unit", "market", "landing", "खरीद", "ख़रीद", "बिक्री", "बेचने", "ಖರೀದಿ", "ಮಾರಾಟ", "ಮಾರಾಟದ").map { fold(it) }.toSet()
    // said after a column, still the same column: "item name", "cloth type", "phone number", "paid or not"
    private val LIST_AFTER = setOf("name", "number", "no", "details", "detail", "id", "or not", "नाम", "का नाम", "की नाम", "के नाम", "ಹೆಸರು", "ka naam", "ki naam", "ke naam", "naam").map { fold(it) }.toSet()

    /**
     * The columns in a list said with no commas, as speech comes: "item name size dropdown small medium large quantity cost price".
     * The longest known name at each place is one column; a word or two that is not known is a column of its own in English
     * (an unknown Hindi or Kannada word would make an unreadable column, so it is left out); "dropdown" makes the column before it
     * a dropdown of the choices said after it.
     */
    /** Things you count are numbers ("balls", "steps", "team size"); a rate that isn't money is a number too ("strike rate"). */
    private fun countedOrRate(f: Field): Field {
        if (f.options.isNotEmpty()) return f
        val n = f.first.lowercase(Locale.ROOT)
        // the price paid for the goods is the Cost price; the price they sell at is the Selling price
        if (n in setOf("purchase price", "buying price", "buy price", "purchase rate", "purchase cost")) return f.copy(first = "Cost price", second = FieldType.MONEY)
        // "next vaccine", "next service": the day it is due
        if (f.second == FieldType.TEXT && n.startsWith("next ") && n.split(' ').size <= 3) return f.copy(second = FieldType.DATE)
        val last = n.substringAfterLast(' ')
        if (f.second == FieldType.TEXT && (last in COUNTED || n in COUNTED_NAMES)) return f.copy(second = FieldType.NUMBER)
        if (f.second == FieldType.MONEY && NOT_MONEY_RATE.any { n == it || n.endsWith(" $it") }) return f.copy(second = FieldType.NUMBER)
        return f
    }
    private val SUBJECTS = setOf("maths", "math", "mathematics", "science", "english", "hindi", "kannada", "sanskrit", "social", "social science",
        "physics", "chemistry", "biology", "computer", "computers", "history", "geography", "evs", "economics", "accounts", "tamil", "telugu", "marathi")
    private val MONEY_WORDS = setOf("income", "expenses", "expense", "savings", "saving", "salary", "earnings", "earning", "spent", "fees", "spending", "profit", "loss")
    /** What the whole request says about a box's kind: "number of tiffins" is a count; maths in a marks app is a mark. */
    private fun typedBySaying(fs: List<Field>, s: String): List<Field> {
        val counted = Regex("\\b(?:number|no|num|count) of (\\w+)").findAll(s).map { it.groupValues[1] }.toSet()
        val marks = has(s, "marks", "mark", "exam", "exams", "score", "scores", "result", "results", "report card", "test", "tests", "grades")
        // "clothes count", "plates count": one number named by the thing counted, never a text column plus a stray Quantity
        val merged = fs.toMutableList()
        var k = 0
        while (k < merged.size - 1) {
            val f = merged[k]; val q = merged[k + 1]
            val w = f.first.lowercase(Locale.ROOT)
            if (f.second == FieldType.TEXT && f.options.isEmpty() && q.first == "Quantity" && q.second == FieldType.NUMBER &&
                Regex("\\b${Regex.escape(w)} count\\b").containsMatchIn(s)) {
                merged[k] = f.copy(second = FieldType.NUMBER); merged.removeAt(k + 1)
            }
            k++
        }
        return merged.map { f ->
            val n = f.first.lowercase(Locale.ROOT)
            when {
                f.second != FieldType.TEXT || f.options.isNotEmpty() -> f
                n in counted || n + "s" in counted || n.removeSuffix("s") in counted -> f.copy(second = FieldType.NUMBER)
                marks && n in SUBJECTS -> f.copy(second = FieldType.NUMBER)
                n.substringAfterLast(' ') in MONEY_WORDS -> f.copy(second = FieldType.MONEY)
                else -> f
            }
        }
    }
    private val COUNTED = setOf("readings", "reading", "glasses", "bunches", "dozen", "litres", "liters", "tiffins", "goal", "target", "marks", "score",
        "attempts", "calls", "orders", "pairs", "packs", "bundles", "balls", "fours", "sixes", "runs", "wickets", "overs", "goals", "points", "steps", "trips", "cans", "bottles",
        "packets", "boxes", "bags", "pieces", "pcs", "people", "persons", "guests", "seats", "count", "units", "hours", "minutes", "laps", "reps", "sets",
        "visits", "sessions", "classes", "nights", "copies", "plates", "meals", "students", "members", "children", "kids", "pages", "km", "kms")
    /** Meter readings: units used = current - previous; the bill = units x the rate said ("8 rupees per unit"). */
    private fun meterSums(s: String, cols: List<Column>, understood: MutableList<String>): List<Column> {
        val prev = cols.firstOrNull { it.name.equals("Previous reading", true) } ?: return cols
        val cur = cols.firstOrNull { it.name.equals("Current reading", true) } ?: return cols
        val units = cols.firstOrNull { it.name.equals("Units used", true) && it.formula == null } ?: return cols
        val rate = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:rupees|rs|₹)?\\s*(?:per|a|an|each|/)\\s*unit").find(s)?.groupValues?.get(1)
        val bill = cols.firstOrNull { it.type == FieldType.MONEY && it.formula == null && it.name.lowercase(Locale.ROOT) in setOf("bill", "amount", "bill amount", "charge", "total") }
        understood += "Units used = Current reading − Previous reading"
        if (rate != null && bill != null) understood += "${bill.name} = Units used × ₹$rate"
        return cols.map { c -> when {
            c === units -> c.copy(formula = "${cur.key} - ${prev.key}")
            rate != null && c === bill -> c.copy(formula = "${units.key} * $rate")
            else -> c
        } }
    }
    /** "savings which is income minus expenses", "profit = sales - cost": the box named, worked out as said. */
    private fun statedSums(s: String, cols: List<Column>, understood: MutableList<String>): List<Column> {
        val m = Regex("\\b([a-z]+(?: [a-z]+)?) (?:which is|that is|is|=|equals|will be|should be) ([a-z]+(?: [a-z]+)?) (minus|plus|times|into|divided by|-|\\+) ([a-z]+(?: [a-z]+)?)\\b").find(s)
        if (m == null) {
            // income, expenses and savings: what is saved is what came in less what went
            val inc = cols.firstOrNull { it.formula == null && it.type == FieldType.MONEY && it.name.equals("Income", true) }
            val exp = cols.firstOrNull { it.formula == null && it.type == FieldType.MONEY && it.name.equals("Expenses", true) }
            val sav = cols.indexOfFirst { it.formula == null && it.name.lowercase(Locale.ROOT) in setOf("savings", "saved", "balance") }
            if (inc == null || exp == null || sav < 0) return cols
            understood += "Worked out by itself: ${cols[sav].name} = Income − Expenses"
            return cols.mapIndexed { x, c -> if (x == sav) c.copy(type = FieldType.MONEY, formula = "${inc.key} - ${exp.key}", required = false) else c }
        }
        fun find(w: String) = cols.firstOrNull { c -> c.type in setOf(FieldType.NUMBER, FieldType.MONEY) && w.split(" ").any { x -> c.name.lowercase(Locale.ROOT).split(" ").any { it.take(4) == x.take(4) } } }
        val a = find(m.groupValues[2]) ?: return cols
        val b = find(m.groupValues[4])?.takeIf { it !== a } ?: return cols
        val op = when (m.groupValues[3]) { "minus", "-" -> "-"; "plus", "+" -> "+"; "times", "into" -> "*"; else -> "/" }
        val name = m.groupValues[1].split(" ").last().replaceFirstChar { it.titlecase(Locale.ROOT) }
        val f = "${a.key} $op ${b.key}"
        val type = if (a.type == FieldType.MONEY || b.type == FieldType.MONEY) FieldType.MONEY else FieldType.NUMBER
        val i = cols.indexOfFirst { it !== a && it !== b && it.name.equals(name, true) }
        understood += "Worked out by itself: $name = ${a.name} ${m.groupValues[3]} ${b.name}"
        return if (i >= 0) cols.mapIndexed { x, c -> if (x == i) c.copy(type = type, formula = f, required = false) else c }
        else cols + Column(Column.keyFor(name, cols.map { it.key }), name, type, formula = f)
    }

    // "meals per day, price per meal, days and monthly bill": the bill is price × meals × days
    private fun perSums(s: String, cols: List<Column>, understood: MutableList<String>): List<Column> {
        if (!Regex("\\bper\\b").containsMatchIn(s) || cols.any { it.formula != null }) return cols
        val bill = cols.lastOrNull { it.type == FieldType.MONEY && Regex("bill|total|amount|payable").containsMatchIn(it.name.lowercase(Locale.ROOT)) } ?: return cols
        val price = cols.singleOrNull { it !== bill && it.type == FieldType.MONEY } ?: return cols
        // an odometer, a reading or an age is noted, never multiplied into a bill
        val counts = cols.filter { it.type == FieldType.NUMBER && !Regex("(?i)odometer|reading|\\bkm\\b|\\bage\\b|rating|score|marks|room|table|year|number").containsMatchIn(it.name) }
        if (counts.isEmpty() || counts.size > 3) return cols
        understood += "${bill.name} = ${(listOf(price) + counts).joinToString(" × ") { it.name }}"
        return cols.map { if (it === bill) it.copy(formula = (listOf(price) + counts).joinToString(" * ") { c -> c.key }) else it }
    }
    private val MEALS = setOf("breakfast", "lunch", "dinner", "snacks", "snack", "tea", "supper")
    private val CHOICE_NAMES = setOf("species", "animal", "type", "breed", "gender", "size", "colour", "color", "category", "mode", "status", "kind", "grade", "shift", "plan", "service", "flavour", "flavor", "priority")
    private val LISTED_PEOPLE = setOf("owner", "tenant", "guardian", "landlord")
    // What a judge said, tidied: "book name" is one box, a count per meal, plain "days", table numbers, a bare "owner".
    private fun tidyAsked(fs: List<Field>, said: String): List<Field> {
        val low = said.lowercase(Locale.ROOT)
        fun cap(w: String) = w.replaceFirstChar { it.titlecase(Locale.ROOT) }
        val out = mutableListOf<Field>()
        fs.forEach { f ->
            val prev = out.lastOrNull()
            val ws = f.first.lowercase(Locale.ROOT).split(" ")
            when {
                f.first == "Name" && !f.naming && prev != null && prev.second == FieldType.TEXT && !prev.first.contains(" ") &&
                    Regex("\\b${Regex.escape(prev.first.lowercase(Locale.ROOT))}s? name\\b").containsMatchIn(low) -> {}
                ws.size >= 2 && ws.all { it in MEALS } -> ws.forEach { out += Field(cap(it), FieldType.NUMBER) }
                f.first == "Quantity" && prev != null && prev.first.lowercase(Locale.ROOT) in MEALS -> {}
                f.first == "Days worked" && !Regex("work|present|attend|labou?r|staff|salary|wage|काम|ಕೆಲಸ").containsMatchIn(low) -> out += f.copy(first = "Days", kind = "Days")
                f.second == FieldType.TEXT && Regex("(table|seat|token|bed) (number|no)").matches(f.first.lowercase(Locale.ROOT)) -> out += f.copy(second = FieldType.NUMBER)
                else -> out += f
            }
        }
        // spoken with no commas: "species dog cat bird" came out as four boxes; the plain words after a box are its choices
        var i = 0
        while (i < out.size) {
            val head = out[i]
            var j = i + 1
            while (j < out.size && out[j].second == FieldType.TEXT && !out[j].first.contains(" ") && out[j].options.isEmpty() &&
                phrases.none { ph -> ph.toks == listOf(out[j].first.lowercase(Locale.ROOT)) }) j++
            val opts = out.subList(i + 1, j).map { it.first }
            if (opts.size >= 2 && head.second in setOf(FieldType.TEXT, FieldType.CHOICE) &&
                Regex("\\b${Regex.escape(head.first.lowercase(Locale.ROOT))}\\s+(?:(?:like|is|or|and|either)\\s+)?" +
                    opts.joinToString("\\s+(?:(?:or|and)\\s+)?") { Regex.escape(it.lowercase(Locale.ROOT)) } + "\\b").containsMatchIn(low)) {
                out[i] = head.copy(second = FieldType.CHOICE, options = opts)
                repeat(opts.size) { out.removeAt(i + 1) }
            }
            i++
        }
        // "species dog, cat, bird": said with commas, the first choice sticks to the box's name; gather them back
        var h = 0
        while (h < out.size) {
            val f = out[h]
            val ws = f.first.lowercase(Locale.ROOT).split(" ")
            if (f.options.isEmpty() && f.second in setOf(FieldType.TEXT, FieldType.CHOICE) && ws.size == 2 && ws[0] in CHOICE_NAMES) {
                Regex("\\b${Regex.escape(ws[0])}\\s+${Regex.escape(ws[1])}((?:\\s*(?:,|/|\\bor\\b|\\band\\b)\\s*[a-z]+\\b)+)").find(low)?.let { m ->
                    val later = out.drop(h + 1).map { it.first.lowercase(Locale.ROOT) }
                    val opts = mutableListOf(ws[1])
                    for (w in m.groupValues[1].split(Regex("\\s*(?:,|/|\\bor\\b|\\band\\b)\\s*")).filter { it.isNotBlank() }) {
                        if (later.any { l -> l.contains(" ") && l.startsWith("$w ") } || phrases.any { ph -> ph.toks == listOf(w) }) break
                        opts += w
                    }
                    if (opts.size >= 2) {
                        out[h] = f.copy(first = cap(ws[0]), second = FieldType.CHOICE, options = opts.map { cap(it) }, kind = cap(ws[0]))
                        out.removeAll { o -> o !== out[h] && o.options.isEmpty() && !o.first.contains(" ") && o.first.lowercase(Locale.ROOT) in opts }
                    }
                }
            }
            h++
        }
        val asked = low.substringAfter(" with ", "")
        LISTED_PEOPLE.forEach { w ->
            if ((Regex("(^|,|\\band\\b|\\bwith\\b)\\s*$w\\s*(,|\\band\\b|$)").containsMatchIn(low) || Regex("\\b$w\\b").containsMatchIn(asked)) &&
                out.none { w in it.first.lowercase(Locale.ROOT) })
                out.add(minOf(1, out.size), Field(cap(w), FieldType.TEXT))
        }
        // "remind me before next vaccine": the next date is a box of its own, even when the list stopped before it
        Regex("\\b(?:remind|alert|notify)\\w*(?: me)?(?: \\d+ days?)? (?:before|on|for|about) (?:the |my |his |her )?next ([a-z]+)").find(low)?.let { m ->
            val w = m.groupValues[1]
            if (out.none { it.first.lowercase(Locale.ROOT).startsWith("next") } && out.any { it.second == FieldType.DATE || w in it.first.lowercase(Locale.ROOT) })
                out += Field("Next $w", FieldType.DATE)
        }
        return out
    }
    private fun wantsNext(s: String) = Regex("\\bnext\\b").containsMatchIn(s)
    private val METER_WHEN = setOf("previous", "current", "old", "new", "opening", "closing", "start", "starting", "end", "ending", "last", "present", "initial", "final")
    private val METER_WHAT = setOf("reading", "readings", "meter", "odometer", "km", "balance", "stock", "count")
    private val COUNTED_NAMES = setOf("team size", "group size", "family size", "batch size", "head count", "headcount", "age")
    private val NOT_MONEY_RATE = listOf("strike rate", "run rate", "heart rate", "growth rate", "conversion rate", "interest rate", "tax rate", "gst rate", "success rate", "pulse rate")

    private fun listedFields(text: String, whole: String = "", knownOnly: Boolean = false): List<Field> {
        val said = fold(whole.substringBefore(text))
        val toks = COMPOUND_OPTIONS.fold(dropdownWords(text.replace(Regex("\\bout of (?:\\d+|five|ten|hundred|twenty|fifty)\\b"), " ")
            .replace(Regex("\\b(goal|target)\\s+(?:\\d+|one|two|three|four|five|six|seven|eight|nine|ten|twelve|fifteen|twenty)\\b"), "$1")).replace("black and white", "black-and-white").replace("b w", "black-and-white")) { t, o -> t.replace(Regex("\\b$o\\b"), o.replace(" ", "-")) }
            .split(" ").filter { it.isNotBlank() }
            .let { t -> t.filterIndexed { x, w -> !(w in setOf("number", "no", "num") && t.getOrNull(x + 1) == "of") } }
        val n = toks.size
        val out = mutableListOf<Field>()
        val pending = mutableListOf<String>()
        val carry = mutableListOf<String>()
        fun cap(ws: List<String>) = ws.joinToString(" ").let { j -> (LIST_ALIAS[j] ?: j).replaceFirstChar { it.titlecase(Locale.ROOT) } }
        fun emit(f: Field) { out.removeAll { it.first.equals(f.first, true) }; out += f }
        fun unknownAt(k: Int) = k < n && toks[k].let { t -> t !in LIST_AND && t != "," && t != "or" && t != "dropdown" && t !in LIST_FILLER && t !in UNITS && t !in WORKED_OUT } && phraseAt(toks, k) == null
        // a word that can name which one it is: "morning" litres, "joining" date, "car" number; never "students", "app" or a number
        fun qualifier(w: String) = w !in LIST_FILLER && w !in LIST_MODIFIER && w !in GENERIC_WHO && w !in WORKED_OUT && w !in intentWords &&
            w.none { isIndic(it) } && !w.all { it.isDigit() } && !(w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) && w !in LIST_AND && w != "or"

        /** The choices said after a column: "small medium large", "haircut, facial, massage", "dr rao dr mehta", "1 to 5". */
        fun choices(start: Int): Pair<List<String>, Int> {
            var k = start
            val opts = mutableListOf<String>()
            val cur = mutableListOf<String>()
            val commas = toks.drop(start).take(16).contains(",")
            // "small medium large, quantity": three words before a comma are three choices, not one
            fun end() { if (cur.isNotEmpty()) { if (cur.size >= 3 && cur[0] !in TITLES) opts += cur else opts += cur.joinToString(" "); cur.clear() } }
            while (k < n) {
                val o = toks[k]
                if (o == ",") {
                    end()
                    if (opts.size >= 2 && toks.getOrNull(k + 1)?.let { it in COUNTED || it in UNITS } == true) break
                    // "dog cat bird, vaccine date": with the choices said, a part that names a known box is the next column
                    if (opts.size >= 2) {
                        var e = k + 1
                        while (e < n && toks[e] != "," && toks[e] !in LIST_AND) e++
                        // only when the part is a known box whole ("due date"), or its first word is said again elsewhere
                        // ("vaccine date … next vaccine"); "massage date" after "haircut, facial" is still a choice and a date
                        val whole = phraseAt(toks, k + 1)?.toks?.size == e - k - 1
                        val again = toks.withIndex().any { (x, t) -> (x < k + 1 || x >= e) && t == toks[k + 1] }
                        if (e - k - 1 >= 2 && (k + 1 until e).any { phraseAt(toks, it) != null } && (whole || again)) break
                    }
                    k++; continue
                }
                if (o == "dropdown") break
                // "… and paid tick box": the word before a tick is a yes / no column, not one more choice
                if (o == "tick" || o == "checkbox") {
                    if (cur.isNotEmpty()) { k -= cur.size; cur.clear() } else if (opts.isNotEmpty()) { k -= opts.removeAt(opts.size - 1).split(" ").size }
                    while (k > start && toks[k - 1] in LIST_AND) k--
                    break
                }
                val to = toks.getOrNull(k + 1) in setOf("to", "till", "until", "-")
                val far = toks.getOrNull(k + 2)
                if (to && far != null && ((o.all { it.isDigit() } && far.all { it.isDigit() }) || (o in MONTHS && far in MONTHS))) {
                    end(); opts += expandRange("$o to $far").split(", "); k += 3; continue
                }
                if (o in LIST_AND || o == "or") {
                    val have = opts.size + (if (cur.isNotEmpty()) 1 else 0)
                    val next = toks.getOrNull(k + 1) ?: break
                    // "cash or upi": still choosing; "small medium large and colour": the list is done
                    if (have < 2 || next in OPTION_WORDS || o == "or" || (unknownAt(k + 1) && k + 2 >= n)) { end(); k++; continue }
                    break
                }
                if (o in LIST_FILLER && o !in OPTION_WORDS) { k++; continue }
                if (o !in OPTION_WORDS && (o in WORKED_OUT || o in GENERIC_WHO || (o in UNITS && opts.isNotEmpty()))) break
                val ph = phraseAt(toks, k)
                if (o !in OPTION_WORDS && ph != null) {
                    val after = k + ph.toks.size
                    val first = opts.isEmpty() && cur.isEmpty()
                    // a known column ends the choices, unless more choices follow it ("food rent travel") or it opens them ("food hotel")
                    val have = opts.size + (if (cur.isNotEmpty()) 1 else 0)
                    // "wash type basic premium date": one choice so far, and a column follows: "premium" is the second choice
                    // "food rent travel": a money word among choices; "service amount commission": the amount is a column
                    val goesOn = (unknownAt(after) && (ph.type == FieldType.TEXT || have == 1)) ||
                        (first && ph.type == FieldType.TEXT && ph.name !in BASIC_TEXT && ph.name !in CHOICE_HEADS && ph.kind !in CHOICE_HEADS && after < n && phraseAt(toks, after) != null) ||
                        (have == 1 && ph.type != FieldType.TEXT && ph.toks.size == 1 && after < n && phraseAt(toks, after) != null)
                    if (!goesOn) break
                }
                if (o in TITLES) { end(); cur += o; k++; continue }
                cur += o
                if (!commas) end()
                k++
            }
            end()
            return opts.map { o ->
                val ws = o.replace("-", " ").split(" ")
                ws.mapIndexed { x, w -> if (w in ACRONYMS) w.uppercase(Locale.ROOT) else if (x == 0 || ws[0] in TITLES) w.replaceFirstChar { it.titlecase(Locale.ROOT) } else w }.joinToString(" ")
            }.distinct() to k
        }

        fun flush() {
            // "block a b c": a head said before single letters is a choice of them ("a" is a letter here, not a word)
            val heads = pending.takeWhile { it.length > 1 }
            val letters = pending.drop(heads.size).filter { it != "or" && it !in LIST_AND }
            if (heads.size in 1..2 && heads.none { it in LIST_FILLER } && letters.size >= 2 && letters.all { it.length == 1 && it[0] in 'a'..'z' }) {
                pending.clear(); emit(Field(cap(heads), FieldType.CHOICE, letters.map { it.uppercase(Locale.ROOT) })); return
            }
            // "share per person": "per …" says what it is counted by, not more of its name
            val perAt = pending.indexOf("per")
            if (perAt > 0) { val stop = minOf(pending.size, perAt + 2); repeat(stop - perAt) { pending.removeAt(perAt) } }
            val raw = pending.filter { it !in LIST_FILLER || it == "or" }
            pending.clear()
            // "present absent half day": three ways a day went, so a choice, not a tick
            if ("present" in raw && "absent" in raw && raw.count { it != "or" && it !in LIST_AND } >= 3) {
                emit(Field("Attendance", FieldType.CHOICE, raw.filter { it != "or" && it !in LIST_AND }.map { it.replace("-", " ").replaceFirstChar { c -> c.titlecase(Locale.ROOT) } })); return
            }
            if (raw.isEmpty() || raw.any { w -> w.any { isIndic(it) } } || raw.all { w -> w.all { it.isDigit() } }) return
            // "previous reading", "current reading", "units used": numbers off a meter, kept under their own names
            if (raw.size == 2 && raw[0] in METER_WHEN && raw[1] in METER_WHAT) { emit(Field(cap(raw), FieldType.NUMBER)); return }
            if (raw.size == 2 && raw[0] == "units" && raw[1] in setOf("used", "consumed")) { emit(Field("Units used", FieldType.NUMBER)); return }
            // things this phone can't do (take a UPI payment, send a message) are said, not columns
            raw.joinToString(" ").let { j -> if (unsupportedIn(j).isNotEmpty() || has(j, *REMIND) || has(j, *RECALL)) return }
            // "returned yes or no" where "returned" was already a column: that column is the tick
            if (out.isNotEmpty() && (CHECK_TAILS.any { it == raw } || raw == listOf("yes") || raw == listOf("no"))) { out[out.size - 1] = out.last().copy(second = FieldType.CHECK, options = emptyList()); return }
            // "rsvp yes no maybe": three answers, so the column before is a choice, not a tick
            if (out.isNotEmpty() && "maybe" in raw && raw.all { it in setOf("yes", "no", "maybe", "or") }) {
                out[out.size - 1] = out.last().copy(second = FieldType.CHOICE, options = listOf("Yes", "No", "Maybe")); return
            }
            // a yes / no box: "returned yes or no", "bought tick", "present or absent"
            CHECK_TAILS.firstOrNull { t -> raw.size > t.size && raw.takeLast(t.size) == t }?.let { t ->
                val head = raw.dropLast(t.size).filter { it != "or" }
                if (head.isNotEmpty() && head.size <= 3) emit(Field(cap(head), FieldType.CHECK))
                return
            }
            if (raw.size == 3 && raw[1] == "or" && raw[2] in ANTONYMS) { emit(Field(cap(raw.take(1)), FieldType.CHECK)); return }
            // a choice named before its choices: "batch morning evening", "plan type monthly quarterly"
            for (k in minOf(3, raw.size - 2) downTo 1) {
                val head = raw.take(k)
                if (CHOICEY.matches(head.joinToString(" ")) && "or" !in head) {
                    val opts = raw.drop(k).filter { it != "or" && it !in LIST_AND }
                    if (opts.size >= 2) { emit(Field(cap(head), FieldType.CHOICE, opts.map { o -> if (o in ACRONYMS) o.uppercase(Locale.ROOT) else o.replaceFirstChar { it.titlecase(Locale.ROOT) } })); return }
                }
            }
            // "iron or wash": a choice with no name said
            if (raw.size >= 3 && raw.count { it == "or" } == raw.size / 2 && raw.filterIndexed { x, w -> x % 2 == 1 && w == "or" }.size == raw.size / 2) {
                val opts = raw.filter { it != "or" }.map { it.replace("-", " ").replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
                if (out.none { it.first == "Type" }) emit(Field("Type", FieldType.CHOICE, opts))
                return
            }
            if (knownOnly) return
            val unit = raw.firstOrNull { it in UNITS && it !in setOf("rupees", "rs") }
            val words0 = raw.filter { it != "or" && it !in UNITS }
            if (unit != null && words0.size in 1..2 && words0.none { it in LIST_MODIFIER || it in WORKED_OUT }) {
                val f = classifyField(words0.joinToString(" "))
                emit(Field((if (f.second == FieldType.NUMBER) f.first else cap(words0)) + (if (unit in SHORT_UNITS) " ($unit)" else " $unit"), FieldType.NUMBER)); return
            }
            val ws = raw.filter { it != "or" && it !in LIST_MODIFIER && it !in WORKED_OUT && !it.all { c -> c.isDigit() } }
            if (ws.isEmpty()) return
            // someone each entry is about: "borrower", "donor"
            if (ws.size == 1 && ws[0] in ROLE_WORDS) { emit(Field(cap(ws), FieldType.TEXT, kind = "Name", naming = true)); return }
            // a word the kind of app already says ("cake" flavour in cake orders) is not a column
            if (ws.size == 1 && said.split(" ").any { x -> x == ws[0] || x == ws[0] + "s" }) return
            (if (ws.size <= 3) listOf(ws) else ws.map { listOf(it) }).forEach { part ->
                val f = classifyField(part.joinToString(" "))
                if (f.first != "Field") emit(Field(cap(part).takeIf { f.second == FieldType.TEXT && f.first.equals(part.joinToString(" "), true) } ?: f.first, f.second))
            }
        }

        var i = 0
        while (i < n) {
            val tk = toks[i]
            if (tk == "dropdown") {
                // the column is what was said before "dropdown": "size dropdown", "veg name dropdown"
                val named = pending.filter { it !in LIST_FILLER && it != "or" }
                pending.clear()
                val target = if (named.isNotEmpty() && named.none { w -> w.any { isIndic(it) } }) {
                    val f = classifyField(named.joinToString(" "))
                    Field(if (f.second == FieldType.TEXT) cap(named) else f.first, FieldType.TEXT)
                } else out.lastOrNull()
                val (opts, next) = choices(i + 1)
                if (target != null && opts.size >= 2) {
                    out.removeAll { it.first.equals(target.first, true) }
                    out += target.copy(second = FieldType.CHOICE, options = opts)
                }
                i = next
                continue
            }
            if (tk == "," || tk in LIST_AND) {
                // "morning and evening litres": the first word waits for the column it names
                val w = pending.filter { it !in LIST_FILLER }
                if (w.size == 1 && w[0] in LIST_CARRY && toks.getOrNull(i + 1) in LIST_CARRY) { carry += w[0]; pending.clear(); i++; continue }
                flush(); i++; continue
            }
            if (tk in WORKED_OUT) { flush(); i++; continue }
            // "car number", "vehicle no", "wood type …": the word before says which
            if ((tk in NUMBER_HEADS || tk in TYPE_HEADS) && phraseAt(toks, i) == null) {
                val before = pending.filter { it !in LIST_FILLER }
                val q = before.lastOrNull()?.takeIf { qualifier(it) && (it !in templateKeyWords.minus(TYPE_OK) || (tk in TYPE_HEADS && choices(i + 1).first.size >= 2)) }
                if (q == null) { pending += tk; i++; continue }
                pending.removeAt(pending.lastIndexOf(q)); flush()
                if (tk in NUMBER_HEADS) { emit(Field(cap(listOf(q)) + " number", FieldType.TEXT)); i++; continue }
                val (opts, next) = choices(i + 1)
                emit(if (opts.size >= 2) Field(cap(listOf(q)) + " type", FieldType.CHOICE, opts) else Field(cap(listOf(q)) + " type", FieldType.TEXT))
                i = if (opts.size >= 2) next else i + 1
                continue
            }
            // "issue date", "service date": a known word that only says which date
            if (tk in DATE_QUAL && phraseAt(toks, i + 1)?.name == "Date") {
                val before = pending.filter { it !in LIST_FILLER }
                val pre = before.lastOrNull()?.takeIf { it in setOf("next", "last", "first", "previous", "expected") }
                if (pre != null) pending.removeAt(pending.lastIndexOf(pre))
                flush()
                emit(Field(cap(listOfNotNull(pre) + tk) + " date", FieldType.DATE))
                i += 1 + phraseAt(toks, i + 1)!!.toks.size
                continue
            }
            val p = phraseAt(toks, i)
            if (p == null || (knownOnly && tk in KNOWN_SKIP && (i == 0 || toks[i - 1] in SKIP_BEFORE))) { if (tk !in LIST_FILLER || pending.isNotEmpty()) pending += tk; i++; continue }
            var j = i + p.toks.size
            val spoken = toks.subList(i, j)
            if (p.type == FieldType.NUMBER && pending.lastOrNull() in UNITS) pending.removeAt(pending.size - 1)
            val before = pending.filter { it !in LIST_FILLER }
            // "student name", "borrower name", "veg name": who or what each entry is
            if (p.name == "Name" && spoken.last() in NAME_WORDS) {
                val x = before.lastOrNull()
                when {
                    x != null && x in GENERIC_WHO -> { pending.removeAt(pending.lastIndexOf(x)); flush(); emit(Field("Name", FieldType.TEXT)) }
                    x != null && x in owners -> { pending.removeAt(pending.lastIndexOf(x)); flush(); emit(Field(classifyField("$x name").first, FieldType.TEXT)) }
                    x == null || x in intentWords || !qualifier(x) -> { flush(); emit(Field("Name", FieldType.TEXT)) }
                    else -> {
                        pending.removeAt(pending.lastIndexOf(x)); flush()
                        emit(Field(if (x in GROUP_NAMES) cap(listOf(x)) + " name" else cap(listOf(x)), FieldType.TEXT, kind = "Name", naming = true))
                    }
                }
                i = j
                while (i < n && toks[i] in NAME_WORDS) i++
                continue
            }
            // qualifiers and owners said before it: "cost price", "parent phone"
            val qual = before.lastOrNull()?.takeIf { (p.kind == "Price" && it in PRICE_QUALIFIER) || (it in owners && p.name in OWNED) }
            // "morning litres", "joining date", "gold rate", "making charges": one column, named by the word before
            val head = (p.type == FieldType.DATE && p.name == "Date") || (p.kind in HEAD_KINDS && (p.kind != "Quantity" || spoken.last() in UNITS)) || p.name in setOf("Size", "Time")
            // "kg bought kg sold": a unit said before the column it measures
            if (p.kind == "Quantity" && spoken.all { it in UNITS } && pending.none { it !in LIST_FILLER }) {
                val nx = toks.getOrNull(j)
                if (nx != null && phraseAt(toks, j)?.type == FieldType.NUMBER) { i = j; continue }
                if (nx != null && unknownAt(j) && qualifier(nx) && nx !in templateKeyWords && spoken.all { it in SHORT_UNITS }) { emit(Field(cap(listOf(nx)) + " (${spoken.joinToString(" ")})", FieldType.NUMBER)); i = j + 1; continue }
            }
            val q = if (qual == null && head) {
                fun ok(w: String) = (qualifier(w) || (p.type == FieldType.DATE && w in DATE_OK)) && w !in owners
                val two = p.type == FieldType.DATE && before.size == 2 && before.all { ok(it) }
                before.takeLast(if (two) 2 else 1).takeIf { qs -> qs.isNotEmpty() && qs.all { ok(it) } &&
                    pending.getOrNull(pending.lastIndexOf(qs.first()) - 1) != "or" }
            } else null
            // "next due date", "last service date": which one of the dates, never a column called "Next"
            val which = if (p.type == FieldType.DATE && qual == null && q == null) before.lastOrNull()?.takeIf { it in setOf("next", "last", "previous", "expected") } else null
            when {
                qual != null -> { pending.removeAt(pending.lastIndexOf(qual)); flush() }
                q != null -> { q.forEach { w -> pending.removeAt(pending.lastIndexOf(w)) }; flush() }
                which != null -> { pending.removeAt(pending.lastIndexOf(which)); flush() }
                before.size == 1 && before[0] in templateKeyWords && before[0] !in ROLE_WORDS -> pending.clear()
                before.isNotEmpty() && before.all { it in LIST_MODIFIER || fold(it).let { w -> w.length > 2 && said.split(" ").any { x -> x == w || x == w + "s" } } } -> pending.clear()
                else -> flush()
            }
            var name = if (p.spoken) cap(spoken) else classifyField(((listOfNotNull(qual)) + spoken).joinToString(" ")).first
            if (!p.spoken && p.name != p.kind && qual == null) name = p.name
            // a phrase said whole ("paid status", "orders delivered") is the column it names
            if (!p.spoken && qual == null && p.toks.size > 1) name = p.name
            if (which != null) name = which.replaceFirstChar { it.titlecase(Locale.ROOT) } + " " + name.lowercase(Locale.ROOT).removeSuffix(" date")
            var type = p.type
            var typed = false
            // words after it that are still it
            loop@ while (j < n) {
                val nx = toks[j]; val two = if (j + 1 < n) nx + " " + toks[j + 1] else ""
                when {
                    two in LIST_AFTER -> j += 2
                    nx in TYPE_HEADS && p.type == FieldType.TEXT -> { typed = true; j++ }
                    nx in LIST_AFTER -> j++
                    p.kind == "Price" && nx in setOf("price", "rate", "कीमत", "दाम").map { fold(it) } -> j++
                    p.name == "Advance" && nx in setOf("paid", "amount", "given", "रकम", "ಮೊತ್ತ").map { fold(it) } -> j++
                    p.name == "Amount" && nx in setOf("given", "paid", "received", "taken", "spent", "due") && (phraseAt(toks, j)?.toks?.size ?: 1) == 1 -> { name = "Amount ${nx}"; j++ }
                    // "orders delivered", "eggs collected": still the count
                    p.type == FieldType.NUMBER && nx in setOf("delivered", "collected", "made", "completed", "done") -> j++
                    // "meals per month", "salary per day": still the same number
                    (p.type == FieldType.NUMBER || p.type == FieldType.MONEY) && nx == "per" && toks.getOrNull(j + 1).let { it != null && it != "," && it !in LIST_AND } -> j += 2
                    // "date given", "date returned": which date it is
                    p.name == "Date" && spoken.size == 1 && nx in setOf("given", "taken", "received", "borrowed", "returned", "lent", "joined", "bought", "sold") -> { name = "Date $nx"; j++ }
                    p.name == "Total" && nx in setOf("pay", "salary", "wage", "wages", "bill", "price", "cost") -> { name = "Total ${nx}"; type = FieldType.MONEY; j++ }
                    // "weight in kg", "yield in kg", "quantity in jars": the unit is part of the number
                    p.type == FieldType.NUMBER && nx in UNITS -> j++
                    p.type == FieldType.NUMBER && nx == "in" && toks.getOrNull(j + 1) in UNITS -> j += 2
                    p.type == FieldType.MONEY && nx == "in" && toks.getOrNull(j + 1) in setOf("rupees", "rs") -> j += 2
                    p.type == FieldType.DATE && phraseAt(toks, j)?.name == "Date" -> j += phraseAt(toks, j)!!.toks.size
                    // "items taken", "things borrowed": one column, what was taken
                    p.name == "Item" && spoken.size == 1 && nx in setOf("taken", "borrowed", "lent", "given", "liya", "liye") -> { name = cap(spoken) + " " + (if (nx.startsWith("li")) "taken" else nx); j++ }
                    // "photo of the cloth", "picture of the pet": one photo column, named by what it shows
                    type == FieldType.PHOTO && nx == "of" && j + 1 < n -> {
                        var k = j + 1
                        while (k < n && toks[k] in setOf("the", "a", "an", "his", "her", "my", "their", "each", "every")) k++
                        val w = toks.getOrNull(k)
                        if (w == null || w == "," || w in LIST_AND || w == "or" || w.all { it.isDigit() }) break@loop
                        val ph = phraseAt(toks, k)
                        val shown = if (ph != null) toks.subList(k, k + ph.toks.size) else listOf(w)
                        name = cap(shown) + " photo"; j = k + shown.size
                    }
                    // "advance amount" is the Advance; "rate amount" and "price amount paid" are two columns
                    p.type == FieldType.MONEY && phraseAt(toks, j)?.name == "Amount" && p.name != "Amount" && p.kind != "Price" &&
                        toks.getOrNull(j + phraseAt(toks, j)!!.toks.size) !in setOf("paid", "given", "received", "due", "taken", "spent") -> j += phraseAt(toks, j)!!.toks.size
                    else -> break@loop
                }
            }
            if (q != null) name = cap(q) + (if (spoken.all { it in SHORT_UNITS }) " (${spoken.joinToString(" ")})" else " " + spoken.joinToString(" "))
            else if (p.kind == "Price" && (qual != null || j > i + p.toks.size)) name = classifyField((listOfNotNull(qual) + toks.subList(i, j)).joinToString(" ")).first
            if (typed && !name.endsWith(" type")) name = cap(spoken) + " type"
            // its choices, said right after: "flavour chocolate vanilla", "service haircut, facial", "colour or black and white"
            if ((p.name in CHOICE_HEADS || typed) && j < n) {
                val (opts, next) = choices(j)
                // a month's choices are months: "month, current reading and paid" is three columns
                if (opts.size >= 2 && (p.name != "Month" || opts.all { it.lowercase(Locale.ROOT) in MONTHS })) {
                    carry.forEach { c -> emit(Field(cap(listOf(c)) + " " + spoken.joinToString(" "), type, kind = p.kind)) }; carry.clear()
                    emit(Field(name, FieldType.CHOICE, opts, kind = p.kind)); i = next; continue
                }
            }
            // numbers said right after a word: "class 8 9 10", "batch 1 2 3", "class 8th 9th 10th", "standard 6 to 10"
            if (p.type == FieldType.TEXT && j < n) {
                val nums = mutableListOf<String>(); var k = j
                while (k < n) {
                    val w = toks[k]
                    val d = Regex("^(\\d{1,3})(?:st|nd|rd|th)?$").find(w)?.groupValues?.get(1)
                    if (d != null) {
                        val far = toks.getOrNull(k + 2)?.let { Regex("^(\\d{1,3})(?:st|nd|rd|th)?$").find(it)?.groupValues?.get(1) }
                        if (toks.getOrNull(k + 1) in setOf("to", "till", "until", "-") && far != null && far.toInt() - d.toInt() in 1..30) {
                            (d.toInt()..far.toInt()).forEach { nums += "$it" }; k += 3; continue
                        }
                        nums += d; k++; continue
                    }
                    if ((w == "," || w == "or" || w in LIST_AND) && nums.isNotEmpty() && toks.getOrNull(k + 1)?.let { Regex("^\\d{1,3}(?:st|nd|rd|th)?$").matches(it) } == true) { k++; continue }
                    break
                }
                if (nums.distinct().size >= 2) { emit(Field(name, FieldType.CHOICE, nums.distinct(), kind = p.kind)); i = k; continue }
            }
            if (p.type == FieldType.TEXT && toks.getOrNull(j) == "or" && p.name !in BASIC_TEXT) {
                val (opts, next) = choices(j + 1)
                if (opts.isNotEmpty()) { emit(Field("Type", FieldType.CHOICE, listOf(cap(spoken)) + opts)); i = next; continue }
            }
            if (q != null) carry.forEach { c -> emit(Field(cap(listOf(c)) + " " + spoken.joinToString(" "), type, kind = p.kind)) }
            carry.clear()
            emit(Field(name, type, kind = p.kind))
            i = j
        }
        flush()
        return out
    }

    private val LIST_ALIAS = mapOf("veg" to "vegetable", "sabzi" to "vegetable", "sabji" to "vegetable", "dob" to "date of birth")
    private val UNITS = setOf("kg", "kgs", "kilo", "kilos", "grams", "gram", "gm", "gms", "litres", "liters", "litre", "liter", "ltr", "ml", "jars", "jar",
        "packets", "packet", "pieces", "piece", "pcs", "cm", "inches", "inch", "minutes", "mins", "boxes", "bags", "dozen", "rupees", "rs")
    /** Choices of two words said without commas: "nail trim", "all rounder". */
    private val COMPOUND_OPTIONS = listOf("all rounder", "wicket keeper", "nail trim", "hair cut", "head massage", "hair spa", "full day", "half day",
        "part time", "full time", "non veg", "push ups", "pull ups", "sit ups", "jumping jacks", "want to read", "to be read", "work from home", "dry clean", "steam iron", "night shift", "day shift", "one way", "round trip", "gift wrap", "home delivery")
    private val SHORT_UNITS = setOf("kg", "kgs", "gm", "gms", "g", "ml", "cm", "ltr", "pcs", "mm", "km")
    private val TITLES = setOf("dr", "mr", "mrs", "ms", "miss", "sri", "shri", "smt")
    private val CHECK_TAILS = listOf(listOf("yes", "or", "no"), listOf("yes", "no"), listOf("or", "not"), listOf("tick"), listOf("checkbox"),
        listOf("check", "box"), listOf("y", "n"), listOf("tick", "box"))
    private val ANTONYMS = setOf("absent", "not", "pending", "unpaid", "no", "undone")
    private val ROLE_WORDS = setOf("borrower", "farmer", "donor", "devotee", "buyer", "client", "friend", "player", "seller", "lender", "teacher",
        "trainer", "coach", "driver", "resident", "visitor", "applicant", "participant", "sponsor", "member name", "subscriber", "trainee")
    private val GENERIC_WHO = setOf("customer", "customers", "student", "students", "patient", "patients", "member", "members", "worker", "workers",
        "employee", "employees", "staff", "person", "people", "kid", "kids", "child", "children", "labour", "labourer", "labourers", "user", "users")
    private val GROUP_NAMES = setOf("team", "shop", "company", "group", "school", "village", "project", "business", "firm", "hotel", "family", "college")
    private val NAME_WORDS = setOf("name", "names", "naam", fold("नाम"), fold("ಹೆಸರು"))
    private val NUMBER_HEADS = setOf("number", "no", "num")
    private val TYPE_HEADS = setOf("type", "types", "kind")
    private val TYPE_OK = setOf("service", "room", "vehicle", "order", "payment")
    private val DATE_QUAL = setOf("issue", "service", "event", "order", "booking", "sale", "test", "return", "bill", "appointment", "visit", "shoot", "exam", "release")
    /** Words for the same date: a policy's renewal is when it expires. */
    private val DATE_SAME = listOf(setOf("rene", "expi", "vali"), setOf("retu", "back"), setOf("read", "deli", "pick"))
    private val DATE_OK = setOf("start", "end", "joining", "birth", "due", "expiry", "delivery", "return", "purchase", "payment", "admission",
        "leaving", "given", "ready", "pickup", "drop", "last", "next", "first", "closing", "opening", "sowing", "harvest")
    private val HEAD_KINDS = setOf("Amount", "Price", "Charge", "Quantity", "Time", "Size", "Fee", "Bill", "Deposit")
    private val OWNED = setOf("Phone", "Address", "Name", "Email", "Notes", "Birthday")
    private val CHOICE_HEADS = setOf("Flavour", "Subject", "Priority", "Payment mode", "Service", "Category", "Role", "Meal", "Plan", "Instrument", "Batch",
        "Size", "Doctor", "Gender", "Colour", "Genre", "Month", "Status", "Section", "Blood group")
    private val BASIC_TEXT = setOf("Name", "Notes", "Address", "Item", "Product", "Problem", "Status", "Email", "Time", "Room", "Class", "Subject", "Section",
        "Title", "Author", "Receipt no", "Device", "Company", "Place")
    /** In a sentence with no list ("note pages and money each day"), words that are only verbs there. */
    private val SKIP_BEFORE = setOf("each", "every", "per", "a", "an", "the", "this", "last", "next", "my", "to", "i", "monthly", "and", "for", "of", "in")
    private val KNOWN_SKIP = setOf("note", "notes", "count", "contact", "service", "plan", "time", "bill", "rate", "month", "event", "deposits", "deposit", "photo", "photos", "image", "picture")
    private val templateKeyWords: Set<String> by lazy { (templates + siteTemplates).flatMap { it.keys }.filter { !it.contains(' ') }.map { fold(it) }.toSet() }

    /**
     * The columns in a sentence with no "with": "employee salary register name salary month paid", "pg residents name room rent advance phone".
     * Reading starts at the first known column (one word earlier, for "juice name"), and only columns we know are taken: the rest of
     * the sentence says what the app is for.
     */
    private fun sentenceFields(s: String): List<Field> {
        if (s.any { isIndic(it) } || Regex("\\b(with|having|columns?|fields?|containing|including|jisme|jismein)\\b").containsMatchIn(s)) return emptyList()
        val toks = s.split(" ").filter { it.isNotBlank() }
        val start = toks.indices.firstOrNull { k -> toks[k] !in KNOWN_SKIP && (phraseAt(toks, k) != null || (toks[k] in TYPE_HEADS && k > 0)) } ?: return emptyList()
        val found = listedFields(toks.drop(maxOf(0, start - 1)).joinToString(" "), s, knownOnly = true)
        return if (found.size >= 2) found else emptyList()
    }

    /** "ग्राहक का नाम फोन नंबर और बकाया", "ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಅಳತೆ ಮತ್ತು ಡೆಲಿವರಿ": the fields we know, in the order said. */
    private fun spokenFields(s: String): List<Pair<String, FieldType>> {
        if (s.none { isIndic(it) }) return emptyList()
        data class Hit(val at: Int, val end: Int, val len: Int, val field: Pair<String, FieldType>)
        val hits = fieldWords.mapNotNull { fw ->
            fw.words.filter { has(s, it) }.mapNotNull { w ->
                val f = fold(w).let { if (it.any { c -> isKannada(c) }) kannadaStem(it) else it }
                val at = s.indexOf(f)
                if (at < 0) null else { var end = at + f.length; while (end < s.length && s[end] != ' ') end++; Hit(at, maxOf(end, at + f.length), f.length, fw.name to fw.type) }
            }.maxByOrNull { it.len }
        }
        val kept = hits.filter { h -> hits.none { o -> o !== h && o.at <= h.at && o.end >= h.end && o.len > h.len && o.at + o.len > h.at } }.sortedBy { it.at }
        // "बाकी रकम", "ಬಾಕಿ ಮೊತ್ತ": a sum and the word for amount after it are one column
        return kept.filterIndexed { x, h -> !(x > 0 && h.field.first == "Amount" && kept[x - 1].field.second == FieldType.MONEY && h.at - kept[x - 1].end <= 1) }
            .map { it.field }.distinctBy { it.first }
    }

    /** A field only when the phrase names one we know: Kannada words we don't know would make an unreadable column. */
    private fun knownField(phrase: String): Pair<String, FieldType>? {
        val p = normalise(phrase)
        return if (fieldWords.any { fw -> fw.words.any { has(p, it) } }) classifyField(phrase) else null
    }

    private fun explicitName(raw: String): String? {
        val m = Regex("(?i)(?:called|named|name it)\\s+[\"“']?([^\"”',.]{2,30})").find(raw)
            ?: Regex(fold("(?:इसका |ऐप का )?नाम\\s+[\"“']?([^\"”',.]{2,30}?)\\s+(?:रखो|रखें|रख दो|रखना)")).find(fold(raw)) ?: return null
        return m.groupValues[1].trim().split(" ").take(4).joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
    }

    /** Numbers said as words, as a recogniser sometimes writes them: "twelve", "बारह", "ಹನ್ನೆರಡು". */
    private val valueWords: List<Pair<String, Int>> = listOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18,
        "nineteen" to 19, "twenty" to 20, "twenty eight" to 28, "thirty" to 30, "forty" to 40, "fifty" to 50, "hundred" to 100,
        "शून्य" to 0, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5, "छह" to 6, "छः" to 6, "सात" to 7, "आठ" to 8, "नौ" to 9, "दस" to 10,
        "ग्यारह" to 11, "बारह" to 12, "तेरह" to 13, "चौदह" to 14, "पंद्रह" to 15, "सोलह" to 16, "सत्रह" to 17, "अठारह" to 18, "उन्नीस" to 19,
        "बीस" to 20, "अट्ठाईस" to 28, "अठाईस" to 28, "तीस" to 30, "चालीस" to 40, "पचास" to 50, "सौ" to 100,
        "ಸೊನ್ನೆ" to 0, "ಒಂದು" to 1, "ಎರಡು" to 2, "ಮೂರು" to 3, "ನಾಲ್ಕು" to 4, "ಐದು" to 5, "ಆರು" to 6, "ಏಳು" to 7, "ಎಂಟು" to 8, "ಒಂಬತ್ತು" to 9,
        "ಹತ್ತು" to 10, "ಹನ್ನೊಂದು" to 11, "ಹನ್ನೆರಡು" to 12, "ಹದಿಮೂರು" to 13, "ಹದಿನಾಲ್ಕು" to 14, "ಹದಿನೈದು" to 15, "ಹದಿನಾರು" to 16,
        "ಹದಿನೇಳು" to 17, "ಹದಿನೆಂಟು" to 18, "ಹತ್ತೊಂಬತ್ತು" to 19, "ಇಪ್ಪತ್ತು" to 20, "ಇಪ್ಪತ್ತೆಂಟು" to 28, "ಮೂವತ್ತು" to 30, "ಐವತ್ತು" to 50, "ನೂರು" to 100,
    ).sortedByDescending { it.first.length }

    // A Kannada number takes a suffix on its stem: "ಹನ್ನೆರಡಕ್ಕೆ" is "to twelve", "ಹದಿನೆಂಟರಷ್ಟು" "about eighteen".
    private val KN_NUMBER_SUFFIX = listOf("", "ಕ್ಕೆ", "ಅಕ್ಕೆ", "ರಷ್ಟು", "ಅರಷ್ಟು", "ಕ್ಕ", "ರಿಂದ", "ರಲ್ಲಿ").map { fold(it) }
    private fun kannadaNumber(token: String, w: String): Boolean {
        val f = fold(w); val stem = f.dropLastWhile { !it.isLetter() }
        return token == f || KN_NUMBER_SUFFIX.any { sfx -> sfx.isNotEmpty() && token == stem + sfx }
    }

    private fun isNumberWord(token: String) = valueWords.any { (w, _) -> !w.contains(' ') && (token == fold(w) || (w.any { isKannada(it) } && kannadaNumber(token, w))) }

    private fun spokenValue(s: String): String? {
        val tokens = s.split(" ").filter { it.isNotBlank() }
        val padded = " " + tokens.joinToString(" ") + " "
        for ((w, n) in valueWords) {
            if (w.any { isKannada(it) }) { if (tokens.any { kannadaNumber(it, w) }) return n.toString() }
            else if (padded.contains(" ${fold(w)} ")) return n.toString()
        }
        return null
    }

    private val numberWords = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "seven" to 7,
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5, "सात" to 7,
        "ಒಂದು" to 1, "ಎರಡು" to 2, "ಮೂರು" to 3, "ನಾಲ್ಕು" to 4, "ಐದು" to 5, "ಏಳು" to 7,
    )

    private val REMIND = arrayOf("remind", "reminds", "reminding", "reminded", "reminder", "reminders", "remainder", "remainders", "remaind", "remined",
        "alert", "alerts", "notify", "notification", "notifications", "notifies", "याद", "रिमाइंडर",
        "ನೆನಪಿಸ", "ಜ್ಞಾಪನೆ", "ರಿಮೈಂಡರ್")

    private val RECALL = arrayOf("similar", "same kind", "last time", "previous", "previously", "earlier payment", "paid before",
        "spent before", "history of", "how often", "when did", "repeat", "recurring",
        "पिछली बार", "पिछला", "पहले कितना", "पहले भी", "मिलता जुलता", "इसी तरह",
        "ಹಿಂದಿನ", "ಕಳೆದ ಬಾರಿ", "ಇದೇ ರೀತಿ", "ಹಿಂದೆ ಎಷ್ಟು")
    private val PAID = arrayOf("paid", "pay", "spent", "spend", "payment", "transaction", "transactions", "expense", "expenses",
        "दिया", "भुगतान", "खर्च", "ಪಾವತಿ", "ಖರ್ಚು", "ಕೊಟ್ಟ")

    fun ordinal(n: Int) = "$n" + if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

    private val DAY_WORDS = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh", "twelfth",
        "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth")

    /** "on the 5th of every month", "every month on the 10th", "har mahine 5 tarikh ko", "हर महीने की 5 तारीख", "ಪ್ರತಿ ತಿಂಗಳ 5ನೇ ತಾರೀಖು": the day, 1-31. */
    fun monthDay(raw: String): Int? {
        var t = raw.lowercase()
        DAY_WORDS.forEachIndexed { i, w -> t = t.replace(Regex("\\b$w\\b"), "${i + 1}th") }
        t = t.replace("last day", "31th")
        val d = "(?<![\\d.,])(\\d{1,2})\\s*(?:st|nd|rd|th|ನೇ)"
        val bare = "(?<![\\d.,])(\\d{1,2})(?![\\d.,])"
        val every = "(?:every|each|a|per)\\s+month|monthly|har\\s+mahin[ea]y?|har\\s+maheen[ea]|हर\\s+महीने|हर\\s+माह|प्रति\\s*माह|ಪ್ರತಿ\\s+ತಿಂಗಳ(?:ು)?"
        val n = listOf(
            Regex("$d\\s+(?:day\\s+)?(?:of\\s+)?(?:the\\s+)?(?:$every)"),
            Regex("(?:$every)\\s+(?:on\\s+|by\\s+)?(?:the\\s+)?(?:ki\\s+|की\\s+|को\\s+)?$d"),
            Regex("(?:$every)\\s+(?:on|by|the|ki|की|को)\\s+(?:the\\s+)?$bare"),
            Regex("(?:^|\\s)(?:on|by)\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)\\b(?!\\s*(?:column|field))"),
            Regex("$bare\\s*(?:ನೇ\\s*)?(?:tarikh|tareekh|tarik|तारीख|तारिख|ತಾರೀಖು|ತಾರೀಕು)"),
        ).firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1)?.toIntOrNull() }
        return n?.takeIf { it in 1..31 }
    }

    private fun daysBefore(s: String): Int? {
        Regex(fold("(\\d+)\\s*(?:days?|din|दिन|ದಿನ)")).find(s)?.let { return it.groupValues[1].toInt().coerceIn(0, 30) }
        numberWords.forEach { (w, n) -> if (Regex(fold("(^|\\s)" + fold(w) + "\\s+(days?|din|दिन|ದಿನ)")).containsMatchIn(s)) return n }
        if (has(s, "same day", "on the day", "उसी दिन", "ಅದೇ ದಿನ")) return 0
        Regex("(\\d+)\\s*weeks?").find(s)?.let { return (it.groupValues[1].toInt() * 7).coerceIn(0, 30) }
        if (Regex("(?:^|\\s)(?:two|2) weeks?").containsMatchIn(s) || has(s, "दो हफ्ते", "ಎರಡು ವಾರ")) return 14
        if (Regex("(?:^|\\s)(?:a|one|1) week").containsMatchIn(s) || has(s, "हफ्ते", "हफ्ता", "सप्ताह", "ವಾರ")) return 7
        return null
    }

    // ---------- dropdowns ----------

    private val DROPDOWN = Regex("\\bdrop[ -]?downs?\\b|\\bpick ?lists?\\b|\\bselect(?:ion)? lists?\\b|\\bchoice lists?\\b|ड्रॉप ?डाउन|ड्राप ?डाउन|ಡ್ರಾಪ್ ?ಡೌನ್")
    /** Choices that are always one word each: "cash upi card", "small medium large". */
    private val OPTION_WORDS = setOf("cash", "upi", "card", "cheque", "check", "online", "credit", "debit", "bank", "neft", "gpay", "paytm", "phonepe", "wallet",
        "small", "medium", "large", "xl", "xxl", "xs", "s", "m", "l", "yes", "no", "maybe", "pending", "done", "paid", "unpaid", "new", "old",
        "red", "blue", "green", "black", "white", "yellow", "pink", "morning", "afternoon", "evening", "night", "veg", "nonveg", "male", "female")

    private val ACRONYMS = setOf("gst", "mrp", "emi", "bmi", "upi", "id", "pan", "gstin", "tds", "atm", "sms", "otp", "vip", "ac", "neft", "imps", "rtgs", "cbse", "icse", "ssc", "puc", "mba", "bba")

    private val ORDINALS = listOf("first" to 0, "1st" to 0, "second" to 1, "2nd" to 1, "third" to 2, "3rd" to 2, "fourth" to 3, "4th" to 3,
        "fifth" to 4, "5th" to 4, "sixth" to 5, "6th" to 5, "seventh" to 6, "7th" to 6, "eighth" to 7, "8th" to 7, "ninth" to 8, "9th" to 8, "tenth" to 9, "10th" to 9) +
        listOf("पहला" to 0, "पहले" to 0, "पहली" to 0, "ಮೊದಲ" to 0, "ಮೊದಲನೇ" to 0, "ಮೊದಲನೆಯ" to 0, "दूसरा" to 1, "दूसरे" to 1, "दूसरी" to 1, "ಎರಡನೇ" to 1, "ಎರಡನೆಯ" to 1,
            "तीसरा" to 2, "तीसरे" to 2, "तीसरी" to 2, "ಮೂರನೇ" to 2, "ಮೂರನೆಯ" to 2, "चौथा" to 3, "चौथे" to 3, "ನಾಲ್ಕನೇ" to 3).map { (w, i) -> fold(w) to i }

    /** "drop down", "drop-down", "pick list": one word, so "drop" is never read as removing a column. */
    private fun dropdownWords(x: String) = DROPDOWN.replace(x, "dropdown")

    /** The column a request points at: "the first column", "the last column", "item", "the first column that is item". */
    private fun pointedColumn(p: AppPlan, phrase: String): com.novarise.offgridstudio.data.Column? {
        val t = " $phrase "
        Regex("(?:that is|that's|which is|i e|ie|called|named|ie the) (?:the )?([\\p{L}\\p{N} %/-]+?)(?: column| field)?(?= and | with | to | into | as |$)").find(phrase)
            ?.let { m -> findColumn(p, m.groupValues[1].trim())?.let { return it } }
        val ord = ORDINALS.firstOrNull { (w, _) -> t.contains(" $w ") }?.second
        val last = Regex(fold(" (?:last|final|आखिरी|आख़िरी|अंतिम|लास्ट|ಕೊನೆಯ|ಕಡೆಯ|ಲಾಸ್ಟ್) (?:column|field|one|कॉलम|कालम|फील्ड|वाला|ಕಾಲಮ್|ಕಾಲಂ|ಫೀಲ್ಡ್) ")).containsMatchIn(t)
        val rest = phrase.split(" ").filter { it.isNotBlank() && it !in dropdownFiller && ORDINALS.none { o -> o.first == it } }.joinToString(" ")
        if (rest.isNotBlank()) findColumn(p, rest)?.let { return it }
        if (ord != null) return p.columns.getOrNull(ord)
        if (last) return p.columns.lastOrNull()
        return null
    }

    private val dropdownFiller = setOf("replace", "change", "make", "convert", "turn", "set", "put", "use", "give", "show", "have", "keep", "want", "need",
        "i", "me", "please", "the", "a", "an", "and", "to", "into", "as", "with", "of", "be", "should", "it", "its", "that", "this", "is", "which", "column",
        "field", "first", "last", "final", "one", "add", "new", "list", "menu", "box", "for", "in", "my", "app", "type", "can", "you", "let", "us", "also", "instead") +
        listOf("आखिरी", "आख़िरी", "अंतिम", "लास्ट", "ಕೊನೆಯ", "ಕಡೆಯ", "ಲಾಸ್ಟ್", "कॉलम", "कालम", "फील्ड", "वाला", "ಕಾಲಮ್", "ಕಾಲಂ", "ಫೀಲ್ಡ್", "हटाओ", "हटा", "दो", "हटाएं",
            "निकालो", "ತೆಗೆದುಹಾಕಿ", "ತೆಗೆಯಿರಿ", "ಅಳಿಸಿ", "को", "का", "ಅನ್ನು").map { fold(it) }

    /** "short and t-shirt", "small, medium, large", "small medium and large" -> the options, as people would write them. */
    private fun optionsFrom(raw: String): List<String> {
        var t = raw.trim()
        t = t.replace(Regex("\\b(?:t[ -]?shirts?|tee[ -]?shirts?)\\b"), "t-shirt")
        t = t.replace(Regex("\\s+(?:in|to|for|on) (?:the |this |my )?(?:app|column|field|list|dropdown|form)\\b.*$"), "")
        t = t.replace(Regex("\\s+(?:only|please|thanks?|thank you)$"), "")
        // "अमाउंट को ड्रॉपडाउन कर दो": the verb is not a choice
        t = t.replace(Regex(fold("(?:^|\\s+)(?:कर दो|करो|कर दें|कर दीजिए|बना दो|बनाओ|बना दें|ಮಾಡಿ|ಮಾಡು|ಮಾಡಿರಿ)$")), "")
        t = t.replace(Regex(fold("^(?:कर दो|करो|कर दें|बना दो|बनाओ|बना दें|ಮಾಡಿ|ಮಾಡು)\\s+")), "")
        t = t.replace(Regex(fold("\\s+(?:के साथ|वाला|वाली|ಜೊತೆ|ಜೊತೆಗೆ)$")), "")
        var parts = t.split(Regex(",|/| and | or | & | और | या | ಮತ್ತು | ಅಥವಾ ")).map { it.trim() }.filter { it.isNotEmpty() }
        val plain = parts.map { it.split(" ").filter { w -> w !in setOf("a", "an", "the", "options", "option", "choices", "choice", "items", "values") }.joinToString(" ") }.filter { it.isNotBlank() }
        parts = plain
        // spoken lists come without commas: "small medium and large"
        parts = parts.flatMap { pt -> val ws = pt.split(" "); if (ws.size >= 2 && ws.all { Regex("\\d+(?:\\.\\d+)?%?").matches(it) }) ws else listOf(pt) }
        parts = parts.flatMap { pt -> val ws = pt.split(" "); if (ws.size >= 2 && ws.all { it in OPTION_WORDS }) ws else listOf(pt) }
        if (parts.size >= 2 && parts.last().split(" ").size == 1) {
            parts = parts.flatMap { pt -> val ws = pt.split(" "); if (ws.size in 2..6 && ws.all { it.length >= 3 }) ws else listOf(pt) }
        }
        // said in one breath with nothing between: "maths science english", "food travel bills shopping"
        if (parts.size == 1 && !t.contains(',')) {
            val ws = parts[0].split(" ")
            if (ws.size in 2..8 && ws.all { it.length >= 3 || it.any { c -> c.isDigit() } }) parts = ws
        }
        val seen = HashSet<String>()
        return parts.map { pt -> pt.split(" ").mapIndexed { i, w -> if (w in ACRONYMS) w.uppercase(Locale.ROOT) else if (i == 0) w.replaceFirstChar { it.titlecase(Locale.ROOT) } else w }.joinToString(" ") }
            .filter { it.length <= 40 && seen.add(it.lowercase(Locale.ROOT)) }
            .take(20)
    }

    /**
     * A dropdown asked for in a change: "replace the first column that is item and put a drop down name them short and t-shirt",
     * "make item a dropdown with short and t-shirt", "add a size dropdown with small, medium and large",
     * "add jeans to the item dropdown", "remove jeans from the item dropdown". Null when the request is not about a dropdown.
     */
    private fun dropdownChange(plan: AppPlan, request: String, s0: String): Result? {
        val s = dropdownWords(s0)
        val asked = s.contains("dropdown") || Regex("\\b(?:should be |make it |as |be )?one of\\b|\\b(?:with |the |as )?(?:options|choices)\\b|\\b(?:chosen|choose|pick|picked|select|selected) from\\b|\\bfrom a list\\b").containsMatchIn(s)
        if (!asked) return null
        // the options keep their commas: read them from the request as written
        val r = expandRange(dropdownWords(fold(request.lowercase(Locale.ROOT)).replace(":", ",").replace(Regex("[\"“”'‘’?!.;()]"), " ").replace(Regex("\\s+"), " ").trim()))
            .replace(Regex("\\b(?:should be |to be |be )?(?:chosen|choose|pick|picked|select|selected) from (?:a |the )?(?:list|these|options)?"), "dropdown with ")
            .replace(Regex("\\s+"), " ").trim()
        val at = r.indexOf("dropdown").takeIf { it >= 0 }
            ?: Regex("\\bone of\\b|\\boptions\\b|\\bchoices\\b").find(r)?.range?.first ?: return null
        val before = r.substring(0, at).trim()
        val after = r.substring(at).removePrefix("dropdown").trim().removePrefix("s ").trim()

        // adding to or taking from an existing dropdown: "add jeans to the item dropdown"
        Regex("^(add|include|put|remove|delete|take out|drop) (.+?) (?:to|in|into|from|out of) (?:the |my )?(.*?)\\s*$").find(before)?.let { m ->
            val col = (if (m.groupValues[3].isBlank()) plan.columns.firstOrNull { it.type == FieldType.CHOICE } else pointedColumn(plan, m.groupValues[3]))
                ?.takeIf { it.type == FieldType.CHOICE }
            if (col != null) {
                val opts = optionsFrom(m.groupValues[2])
                val remove = m.groupValues[1] in setOf("remove", "delete", "take out", "drop")
                val next = if (remove) col.options.filter { o -> opts.none { it.equals(o, true) } }
                           else col.options + opts.filter { o -> col.options.none { it.equals(o, true) } }
                if (next == col.options) return Declined(if (remove) "${col.name} has no such choice. Its choices are: ${col.options.joinToString()}." else "${col.name} already has ${opts.joinToString()}.")
                if (next.isEmpty()) return Declined("A dropdown needs at least one choice. ${col.name} keeps ${col.options.joinToString()}.")
                return Changed(plan.copy(columns = plan.columns.map { if (it.key == col.key) it.copy(options = next) else it }),
                    listOf("${col.name} choices: ${next.joinToString()}"))
            }
            val plain = if (m.groupValues[3].isBlank()) null else pointedColumn(plan, m.groupValues[3])
            if (plain != null) {
                val opts = optionsFrom(m.groupValues[2])
                return Declined("${plain.name} isn't a dropdown yet. Say \"make ${plain.name} a dropdown with ${(opts + "…").joinToString(" and ")}\".")
            }
        }

        // the options: "name them short and t-shirt", "with short and t-shirt", "of small, medium and large"
        val lead = "^(?:(?:list|menu|box|column|field)\\s+)?"
        val says = "(?:name them|names?|named|call them|called|with (?:the )?(?:options?|choices?|values?)(?: of| as| like| are)?|(?:options?|choices?|values?)(?: are| as| like| of)?|having|containing|such as|like|with|of|for|showing|listing)"
        var newName = ""
        var optText: String
        // "add a dropdown for size with small, medium and large"
        val named = Regex(lead + "(?:for|of|called|named) ([\\p{L}\\p{N} %-]+?) (?:and )?$says\\s+(.+)$").find(after)
        val onlyName = Regex(lead + "(?:for|of|called|named) (?:the |a |my )?([\\p{L}\\p{N} %-]+?)(?: column| field)?$").find(after)
        if (named != null) { newName = named.groupValues[1].trim(); optText = named.groupValues[2] }
        else if (onlyName != null && !Regex(",| and | or |/").containsMatchIn(onlyName.groupValues[1])) { newName = onlyName.groupValues[1].trim(); optText = "" }
        else optText = Regex(lead + "(?:(?:and )?$says\\s+)?(.+)$").find(after)?.groupValues?.get(1).orEmpty()
        var options = optionsFrom(optText)
        var before2 = before
        if (options.isEmpty()) {
            Regex("^(.+?) (?:column |field )?(?:with|having|of|like|such as|options?|choices?) (.+?)(?: as| in| into| for| using)?(?: a| an| the)?$").find(before)?.let { m ->
                val o = optionsFrom(m.groupValues[2]); if (o.size >= 2) { options = o; before2 = m.groupValues[1] }
            }
        }
        if (options.isEmpty()) {
            // "add batch timing morning evening as options": the field is the choice-like start
            val lead2 = Regex("^(?:please )?(?:add|include|i (?:also )?(?:need|want)|put|make|create)(?: a| an| the| one)? ").find(before)
            val body = (if (lead2 != null) before.substring(lead2.value.length) else before).replace(Regex(" (?:as|in|into|for|with)(?: a| an| the)?$"), "").trim()
            val ws = body.split(" ")
            for (n in minOf(3, ws.size - 1) downTo 1) {
                val nm = ws.take(n).joinToString(" ")
                if (!CHOICEY.matches(nm)) continue
                val o = optionsFrom(ws.drop(n).joinToString(" "))
                if (o.size >= 2) { options = o; before2 = (lead2?.value ?: "") + nm; break }
            }
        }
        if (options.isEmpty()) {
            // "add a dropdown for milk type cow buffalo toned"
            Regex("^(?:for|of|called|named) (?:the |a |my )?(.+)$").find(after)?.let { m ->
                val ws = m.groupValues[1].split(" ")
                for (n in minOf(3, ws.size - 1) downTo 1) {
                    val nm = ws.take(n).joinToString(" ")
                    if (!CHOICEY.matches(nm)) continue
                    val o = optionsFrom(ws.drop(n).joinToString(" "))
                    if (o.size >= 2) { options = o; newName = nm; break }
                }
            }
        }

        // which column: the words before "dropdown"; "replace item with a size dropdown" names it Size
        var target = before2
        Regex("^(.*?) (?:with|by|into|to|for) (?:a |an |the )?([\\p{L}\\p{N} %-]*)$").find(before2)?.let { m ->
            if (m.groupValues[1].isNotBlank()) { target = m.groupValues[1]; if (newName.isEmpty()) newName = m.groupValues[2] }
        }
        val adding = Regex("^(?:please )?(?:add|include|i (?:also )?(?:need|want)|put|give me|create|new)\\b").containsMatchIn(before) &&
            !Regex("\\b(?:replace|change|make|convert|turn)\\b").containsMatchIn(before)
        val nameKeep = dropdownFiller - setOf("type", "list", "new", "one", "box", "first", "last")
        val nameWords = newName.split(" ").filter { it.isNotBlank() && it !in nameKeep }.joinToString(" ")
            .replaceFirstChar { it.titlecase(Locale.ROOT) }
        val targetWords = target.split(" ").filter { it.isNotBlank() && it !in nameKeep && it !in setOf("dropdown") }.joinToString(" ")
        // "add a dropdown for class" when Class is already there, "i want item to be a dropdown": that column becomes the dropdown
        val sameNamed = nameWords.ifBlank { targetWords }.takeIf { it.isNotBlank() }?.let { n ->
            plan.columns.firstOrNull { it.name.equals(n, true) || matchWords(it.name) == matchWords(n) } ?: personColumn(plan, n) }
        val col = if (adding) sameNamed else pointedColumn(plan, target)
            ?: pointedColumn(plan, before2)

        if (options.isEmpty()) return Declined(
            if (col == null && nameWords.isNotBlank()) "Say the choices for $nameWords, like: \"add a $nameWords dropdown with Small, Medium and Large\"."
            else "Say the choices for the dropdown, like: \"make ${col?.name ?: "Item"} a dropdown with Short and T-shirt\".")
        if (col != null) {
            val renamed = nameWords.takeIf { it.isNotBlank() && findColumn(plan, it)?.key != col.key && !it.equals(col.name, true) && adding.not() &&
                Regex("\\b(?:with|by)\\b").containsMatchIn(before) }
            val updated = col.copy(name = renamed ?: col.name, type = FieldType.CHOICE, options = options, formula = null)
            val p = plan.copy(
                columns = plan.columns.map { if (it.key == col.key) updated else it },
                totalKey = plan.totalKey.takeIf { it != col.key },
                reminder = plan.reminder?.takeIf { it.dateKey != col.key },
            )
            return Changed(p, listOfNotNull(
                renamed?.let { "Column ${col.name} renamed to $it" },
                "${updated.name} is now a dropdown: ${options.joinToString()}",
                "Old entries keep what they had",
            ))
        }
        // a new dropdown column: "add a size dropdown with small, medium and large"
        val name = (nameWords.ifBlank { targetWords.replaceFirstChar { it.titlecase(Locale.ROOT) } }).ifBlank { "Type" }
        if (plan.columns.any { it.name.equals(name, true) }) return Declined("${plan.name} already has a $name column. Say \"make $name a dropdown with ${options.joinToString(" and ")}\".")
        val c = com.novarise.offgridstudio.data.Column(com.novarise.offgridstudio.data.Column.keyFor(name, plan.columns.map { it.key }), name, FieldType.CHOICE, options = options)
        return Changed(plan.copy(columns = plan.columns + c), listOf("New dropdown: $name (${options.joinToString()})"))
    }

    // ---------- everyday ways of asking for a change ----------

    /**
     * "work out amount" (litres × rate), "show balance automatically" (total − advance), "total after discount" (price − discount).
     * Adds what is missing to work it out from, and says so.
     */
    private fun workedOut(plan: AppPlan, s: String): Pair<AppPlan, List<String>>? {
        val auto = Regex("\\b(?:work(?:ed)? out|calculate[sd]?|auto(?:matic(?:ally)?)?|by itself|itself|on its own|multiply|multiplied|minus|after discount|less discount)\\b").containsMatchIn(s)
        if (!auto) return null
        var p = plan
        val said = mutableListOf<String>()
        fun col(vararg w: String, type: FieldType? = null) = w.firstNotNullOfOrNull { word -> p.columns.firstOrNull { c -> (type == null || c.type == type) && matchWords(c.name).any { h -> sameWord(h, word) } } }
        fun add(n: String, t: FieldType): Column {
            val c = Column(Column.keyFor(n, p.columns.map { it.key }), n, t)
            p = p.copy(columns = p.columns + c); said += "New column: $n (${t.label})"; return c
        }
        fun setFormula(name: String, f: String, vararg like: String) {
            val have = col(*like, type = FieldType.MONEY)?.takeIf { it.formula == null } ?: col(*like)?.takeIf { it.formula == null && it.type != FieldType.DATE }
            val c = have?.copy(type = FieldType.MONEY, formula = f) ?: Column(Column.keyFor(name, p.columns.map { it.key }), name, FieldType.MONEY, formula = f)
            p = p.copy(columns = if (have != null) p.columns.map { if (it.key == have.key) c else it } else p.columns + c)
            if (p.totalKey == null) p = p.copy(totalKey = c.key)
            said += "${c.name}, worked out by itself (${Formula.readable(p, c)})"
        }
        when {
            Regex("\\b(?:balance|pending|due amount|remaining amount|outstanding)\\b").containsMatchIn(s) && !has(s, "stock") -> {
                val total = col("total", "bill", "fee", "fees", "price", "charge", "charges", "cost", type = FieldType.MONEY)?.takeIf { it.formula == null && !Regex("(?i)balance").containsMatchIn(it.name) } ?: add("Total", FieldType.MONEY)
                val paid = col("advance", "paid", "received", "deposit", type = FieldType.MONEY)?.takeIf { it.formula == null } ?: add("Advance", FieldType.MONEY)
                setFormula("Balance", "${total.key} - ${paid.key}", "balance", "pending", "outstanding", "due")
            }
            Regex("\\b(?:after discount|less discount|discounted|minus discount|net)\\b").containsMatchIn(s) -> {
                val disc = col("discount", type = FieldType.MONEY) ?: add("Discount", FieldType.MONEY)
                val base = col("selling", "price", "mrp", "amount", "total", "bill", type = FieldType.MONEY)?.takeIf { it.key != disc.key && it.formula == null } ?: add("Price", FieldType.MONEY)
                setFormula("Total after discount", "${base.key} - ${disc.key}", "after discount", "net")
            }
            Regex("\\b(?:amount|total|bill|cost|price|value)\\b").containsMatchIn(s) -> {
                val qty = p.columns.firstOrNull { c -> c.formula == null && (c.type == FieldType.NUMBER) && Regex("(?i)litre|liter|kg|kilo|quantity|qty|pieces|units|count|hours|days|nos|dozen|metre|meter|gram|packet").containsMatchIn(c.name) }
                    ?: return if (said.isEmpty()) null else p to said
                val rate = col("rate", "price", "per", "cost", type = FieldType.MONEY)?.takeIf { it.formula == null } ?: add("Rate", FieldType.MONEY)
                setFormula("Amount", "${qty.key} * ${rate.key}", "amount", "total", "bill", "value")
            }
            else -> return null
        }
        return p to said
    }

    /** A column named only by its kind ("Date", "Name", "Phone") keeps the person's own words: "Expiry date", "Purchase date", "Supplier phone". */
    private fun refineField(piece: String, got: Pair<String, FieldType>): Pair<String, FieldType> {
        val (name, type) = got
        val ws = piece.lowercase(Locale.ROOT).split(" ").filter { it.isNotBlank() }
        if (ws.any { it == "mrp" }) return "MRP" to FieldType.MONEY
        if (ws.any { it == "hsn" }) return "HSN code" to FieldType.TEXT
        if (ws.size == 1 && ws[0] in setOf("attendance", "present")) return "Present" to FieldType.CHECK
        if (name in setOf("Date", "Name", "Phone", "Amount") && ws.none { it.any { c -> isIndic(c) } }) {
            val q = ws.filter { it !in QUALIFIER_SKIP && it.length >= 3 && it !in fillerWords }
            if (q.isNotEmpty() && q.size <= 2) {
                val label = (q + name.lowercase(Locale.ROOT)).joinToString(" ").replaceFirstChar { it.titlecase(Locale.ROOT) }
                return label to type
            }
        }
        // "morning litres", "opening stock": the time or kind said first is part of the name
        if (ws.size in 2..3 && ws.first() in LIST_CARRY && ws.none { it.any { c -> isIndic(c) } } && type != FieldType.TEXT)
            return ws.joinToString(" ").replaceFirstChar { it.titlecase(Locale.ROOT) } to type
        val fixed = name.split(" ").mapIndexed { i, w ->
            when {
                w.lowercase(Locale.ROOT) in ACRONYMS -> w.uppercase(Locale.ROOT)
                else -> w
            }
        }.joinToString(" ")
        return fixed to type
    }

    /** Fields whose values are usually one of a few: "priority high medium low", "payment mode cash or upi". */
    private val CHOICEY = Regex("^(?:exercise|workout|activity|species|rsvp|response|role|position|course|stream|priority|status|size|colou?r|gender|sex|category|type|kind|mode|method|payment (?:mode|method|type)|mode of payment|shift|grade|level|plan|plan type|batch|batch timing|timing|blood group|membership(?: type)?|stage|condition|quality|rating|department|branch|section|area|zone|route|unit|frequency|source|channel|platform|board|medium|language|session|slot|time slot|room type|vehicle type|service(?: type)?|order type|delivery type|work type|urgency|month|day|weekday|meal|meal type|fuel type|[\\p{L}]+ (?:type|kind|category|mode|method|status|size|level|grade|plan|shift|slot|timing|group))$")
    private val BODY = listOf("chest", "bust", "waist", "hip", "hips", "length", "shoulder", "sleeve", "sleeves", "neck", "collar", "inseam", "thigh", "arm", "armhole",
        "knee", "bottom", "seat", "height", "weight", "wrist", "back", "front", "rise", "cuff", "calf", "ankle", "top length", "full length")
    private val QUALIFIER_SKIP = setOf("date", "of", "the", "a", "an", "name", "names", "phone", "number", "no", "mobile", "contact", "amount", "column", "field", "on", "for",
        "add", "also", "new", "my", "their", "his", "her", "its", "and", "to", "in", "with", "please", "column", "cell", "whatsapp", "rs", "rupees", "money", "value")
    private val LIST_CARRY = setOf("morning", "evening", "night", "afternoon", "daily", "weekly", "monthly", "yearly", "opening", "closing", "first", "second", "third",
        "old", "new", "front", "back", "left", "right", "min", "max", "minimum", "maximum", "start", "end", "starting", "ending", "buying", "selling", "cost", "sale",
        "home", "office", "work", "personal", "upper", "lower", "top", "bottom", "previous", "current", "last", "next", "cash", "online", "advance", "full", "half")
    private val MONTHS = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")

    /** "january to march" -> the three months; "1 to 5" -> 1, 2, 3, 4, 5; "class 1 to 5" -> Class 1 … Class 5. */
    private fun expandRange(t: String): String {
        Regex("\\b(${MONTHS.joinToString("|")}) (?:to|till|until|through|-) (${MONTHS.joinToString("|")})\\b").find(t)?.let { m ->
            val a = MONTHS.indexOf(m.groupValues[1]); val b = MONTHS.indexOf(m.groupValues[2])
            if (a >= 0 && b >= a) return t.replace(m.value, MONTHS.subList(a, b + 1).joinToString(", "))
        }
        Regex("\\b([\\p{L}]+ )?(\\d{1,3})(?:st|nd|rd|th)? (?:to|till|until|-) (\\d{1,3})(st|nd|rd|th)?\\b").find(t)?.let { m ->
            val a = m.groupValues[2].toInt(); val b = m.groupValues[3].toInt()
            val pre = m.groupValues[1].takeIf { it.isNotBlank() && it.trim() !in setOf("from", "of", "with", "and", "options", "choices") }.orEmpty()
            val th = m.groupValues[4].isNotEmpty()
            fun suf(n: Int) = if (!th) "" else if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
            if (b > a && b - a <= 20) return t.replace(m.value, (a..b).joinToString(", ") { "$pre$it${suf(it)}" })
        }
        return t
    }

    /** The column a word for "who each entry is" points at: "student", "customer", "patient" in a list whose first column names them. */
    private fun personColumn(plan: AppPlan, phrase: String): com.novarise.offgridstudio.data.Column? {
        val w = phrase.trim().split(" ").filter { it.isNotBlank() && it !in setOf("the", "a", "my", "name", "names", "column") }
        val people = setOf("student", "students", "customer", "customers", "client", "clients", "patient", "patients", "member", "members", "person", "people",
            "party", "tenant", "tenants", "employee", "employees", "worker", "workers", "staff", "child", "kid", "buyer", "guest", "guests", "player", "players", "donor")
        if (w.size != 1 || w[0] !in people) return null
        return plan.titleColumn?.takeIf { it.type == FieldType.TEXT && Regex("(?i)name").containsMatchIn(it.name) }
    }

    /** Requests that are not "add X" or "remove X" as such: making a column required, moving it, privacy, "I don't need X", "call X Y". */
    private fun everydayChange(plan: AppPlan, request: String, s: String, depth: Int): Result? {
        if (depth > 2) return null
        val raw = expandRange(dropdownWords(fold(request.lowercase(Locale.ROOT)).replace(Regex("[\"\u201C\u201D'\u2018\u2019?!.;()]"), " ").replace(":", ",")
            .replace(Regex("\\s+"), " ").trim()))

        // "make it private", "password protect it": the fingerprint lock
        val privacy = Regex("\\b(?:make|keep) (?:it|this|the app|my app|this app)? ?(?:private|secure|secret|safe)\\b|\\bpassword protect|\\bprotect (?:it|this|the app|my data)|\\bsecure (?:it|this|the app)|\\bnobody (?:else )?(?:can|should) (?:open|see)|\\bpin lock|\\bface lock").containsMatchIn(s)
        if (privacy && !plan.lock) return Changed(plan.copy(lock = true), listOf("Fingerprint lock added"))
        if (privacy) return Declined("${plan.name} is already locked with your fingerprint.")
        if (has(s, *LOCK) && Regex("\\b(?:remove|unlock|delete|stop|turn off|switch off|no|dont|don t|disable|take off)\\b").containsMatchIn(s) && !plan.lock)
            return Declined("${plan.name} isn't locked, so there is nothing to remove.")

        // "i don't need the cost price column anymore", "no need of date", "notes is not needed"
        (Regex("^(?:i |we )?(?:do not|dont|don t|no longer|never) (?:need|want|use|require)(?: the| any| a| this)? (.+?)(?: column| field)?(?: any ?more| now| here| in (?:it|this|the app))*$").find(s)
            ?: Regex("^(?:there is )?no need (?:of|for) (?:the |a |any )?(.+?)(?: column| field)?$").find(s)
            ?: Regex("^(?:the )?(.+?)(?: column| field)? (?:is|are) (?:not needed|not required|not useful|useless|unnecessary|extra)$").find(s))?.let { m ->
            val what = m.groupValues[1].trim()
            if (findColumn(plan, what) != null || personColumn(plan, what) != null) return change(plan, "remove the $what column")
        }

        // "call the stock column opening stock" (without "to" or "as")
        Regex("^(?:please )?call (?:the |my )?(.+?) (?:column|field) (?!to |as )(.+)$").find(s)?.let { m ->
            if (findColumn(plan, m.groupValues[1]) != null) return change(plan, "rename ${m.groupValues[1]} to ${m.groupValues[2]}")
        }

        // "make selling price required", "phone should be compulsory", "make notes optional"
        (Regex("^(?:please )?(?:make|set|mark|keep) (?:the |my )?(.+?)(?: column| field)? (?:as |to )?(?:a )?(required|compulsory|mandatory|must fill|must be filled|necessary|needed always|optional|not required|not compulsory|not mandatory)(?: field| column)?$").find(s)
            ?: Regex("^(?:the )?(.+?)(?: column| field)? (?:is|should be|must be|has to be) (required|compulsory|mandatory|filled always|always filled|optional|not required|not compulsory|not mandatory)$").find(s))?.let { m ->
            val col = findColumn(plan, m.groupValues[1]) ?: personColumn(plan, m.groupValues[1])
                ?: return Declined("There is no \"${m.groupValues[1]}\" column in ${plan.name}. The columns are: ${plan.columns.joinToString { it.name }}.")
            if (col.formula != null) return Declined("${col.name} is worked out by itself, so it is always filled.")
            val req = !Regex("optional|not ").containsMatchIn(m.groupValues[2])
            if (col.required == req) return Declined(if (req) "${col.name} is already required." else "${col.name} is already optional.")
            return Changed(plan.copy(columns = plan.columns.map { if (it.key == col.key) it.copy(required = req) else it }),
                listOf(if (req) "${col.name} must be filled before saving" else "${col.name} can be left empty"))
        }

        // "move date to the first column", "put phone after name", "show amount at the top"
        (Regex("^(?:please )?(?:move|put|shift|place|bring|show|keep) (?:the |my )?(.+?)(?: column| field)? (?:to |at |in |as )?(?:the )?(first|top|start|beginning|front|last|end|bottom|second|third|fourth)(?: column| place| position| of the list| of the form)?$").find(s)
            ?: Regex("^(?:please )?(?:move|put|shift|place|bring|keep) (?:the |my )?(.+?)(?: column| field)? (before|after|next to|below|above|under) (?:the )?(.+?)(?: column| field)?$").find(s))?.let { m ->
            val col = findColumn(plan, m.groupValues[1]) ?: personColumn(plan, m.groupValues[1]) ?: return@let
            val rest = plan.columns.filter { it.key != col.key }
            val where = m.groupValues[2]
            val at = when (where) {
                "first", "top", "start", "beginning", "front" -> 0
                "second" -> 1; "third" -> 2; "fourth" -> 3
                "last", "end", "bottom" -> rest.size
                else -> {
                    val other = findColumn(plan, m.groupValues[3]) ?: personColumn(plan, m.groupValues[3])
                        ?: return Declined("There is no \"${m.groupValues[3]}\" column in ${plan.name}. The columns are: ${plan.columns.joinToString { it.name }}.")
                    val i = rest.indexOfFirst { it.key == other.key }
                    if (where in setOf("before", "above")) i else i + 1
                }
            }.coerceIn(0, rest.size)
            val cols = rest.take(at) + col + rest.drop(at)
            if (cols == plan.columns) return Declined("${col.name} is already there.")
            return Changed(plan.copy(columns = cols), listOf("${col.name} moved to place ${at + 1} of ${cols.size}"))
        }

        // "show me total profit", "i want the total of balance", "add a total of amount"
        (Regex("(?:show|give|see|display|want|need|calculate|keep)(?: me)?(?: a)?(?: the)? (?:grand )?total (?:of |for )?(?:the |my |all )?(.+?)(?: column| amount)?$").find(s)
            ?: Regex("^(?:please )?(?:add|put)(?: a| the)? (?:grand )?total (?:of|for) (?:the |my |all )?(.+?)(?: column)?$").find(s))?.let { m ->
            val words = matchWords(m.groupValues[1])
            val col = findColumn(plan, m.groupValues[1])?.takeIf { it.type == FieldType.MONEY }
                ?: plan.columns.firstOrNull { c -> c.type == FieldType.MONEY && words.isNotEmpty() && words.all { w -> matchWords(c.name).any { sameWord(it, w) } } }
            if (col != null) {
                if (plan.totalKey == col.key) return Declined("${plan.name} already shows the total of ${col.name} at the top of its list.")
                return Changed(plan.copy(totalKey = col.key), listOf("Total of ${col.name}"))
            }
        }

        // "i want to know the profit margin" when Profit % is already worked out
        if (Regex("\\b(?:profit|margin|markup)\\b").containsMatchIn(s) && Regex("\\b(?:margin|percent|percentage|%)").containsMatchIn(s) && !has(s, "remove", "delete", "hide")) {
            plan.columns.firstOrNull { it.formula != null && Formula.isPercentName(it.name) && Regex("(?i)profit|margin").containsMatchIn(it.name) }?.let {
                return Declined("${plan.name} already works out ${it.name} for each entry.")
            }
        }

        // "remind me when remaining is low": a level to warn at, not a date
        if (lowStockAsked(s) || (has(s, *REMIND) && Regex("\\b(?:low|runs? out|running out|finish(?:es)?|below|less than|under)\\b").containsMatchIn(s) &&
                plan.columns.any { Regex("(?i)remaining|stock|quantity").containsMatchIn(it.name) })) {
            if (plan.columns.any { it.name == "Reorder at" }) return Declined("${plan.name} already warns you when stock falls to Reorder at.")
            val c = Column(Column.keyFor("Reorder at", plan.columns.map { it.key }), "Reorder at", FieldType.NUMBER)
            val left = plan.columns.firstOrNull { it.name == "Remaining" } ?: plan.columns.firstOrNull { it.name == "Stock" || it.name == "Quantity" }
            return Changed(plan.copy(columns = plan.columns + c), listOf("New column: Reorder at (${FieldType.NUMBER.label})",
                "Warns you when ${left?.name ?: "stock"} falls to Reorder at"))
        }

        // "add measurements: chest, waist, length", "add chest waist and length measurements"
        if (Regex("\\bmeasurements?\\b|\\bnaap\\b|नाप|ಅಳತೆ").containsMatchIn(s) && !has(s, "remove", "delete", "hide")) {
            val found = BODY.filter { b -> Regex("\\b$b\\b").containsMatchIn(s) }.filterNot { b -> BODY.any { o -> o != b && o.contains(b) && Regex("\\b$o\\b").containsMatchIn(s) } }
            if (found.isNotEmpty()) {
                var p = plan
                val done = mutableListOf<String>()
                found.distinctBy { it.removeSuffix("s") }.forEach { b ->
                    val n = b.replaceFirstChar { it.titlecase(Locale.ROOT) }
                    if (p.columns.none { it.name.equals(n, true) }) {
                        p = p.copy(columns = p.columns + Column(Column.keyFor(n, p.columns.map { it.key }), n, FieldType.NUMBER))
                        done += "New column: $n (${FieldType.NUMBER.label})"
                    }
                }
                return if (done.isEmpty()) Declined("${plan.name} already has ${found.joinToString()}.") else Changed(p, done)
            }
        }

        // "add a checkbox for delivered", "add delivered yes or no", "add a tick for paid"
        (Regex("^(?:please )?(?:add|include|i (?:also )?need|i want|put)(?: a| an| one)? (?:checkbox|check box|tick ?box|tick|yes ?no|yes or no|yes/no)(?: column| field)? (?:for|to (?:show|mark)|of|called|named) (?:the |if |whether )?(.+?)$").find(s)
            ?: Regex("^(?:please )?(?:add|include|i (?:also )?need|i want|put)(?: a| an| the)? (.+?) (?:column |field )?(?:as )?(?:a )?(?:checkbox|check box|tick ?box|tick|yes ?no|yes or no|yes/no)(?: column| field)?$").find(s))?.let { m ->
            val w = m.groupValues[1].trim().split(" ").filter { it.isNotBlank() && it !in setOf("is", "it", "was", "has", "been", "or", "not", "column", "field") }.joinToString(" ")
            if (w.isEmpty()) return@let
            val name = w.replaceFirstChar { it.titlecase(Locale.ROOT) }
            plan.columns.firstOrNull { it.type == FieldType.CHECK && (matchWords(it.name).any { h -> matchWords(name).any { sameWord(h, it) } }) }?.let {
                return Declined("${plan.name} already has a ${it.name} tick.")
            }
            val c = Column(Column.keyFor(name, plan.columns.map { it.key }), name, FieldType.CHECK)
            return Changed(plan.copy(columns = plan.columns + c), listOf("New column: $name (${FieldType.CHECK.label})"))
        }

        // "add priority high medium low", "add payment mode cash or upi", "i need a category like casual, formal, party wear"
        Regex("^(?:please )?(?:add|include|i (?:also )?(?:need|want)|we need|put|also keep|give me)(?: a| an| the| one)? (.+)$").find(raw)?.let { m ->
            val body = m.groupValues[1].replace(Regex("\\s+(?:column|field)\\b"), "").trim()
            val words = body.split(" ")
            // the longest start that is a choice-like field, then its options
            for (n in minOf(3, words.size - 1) downTo 1) {
                val name = words.take(n).joinToString(" ").trimEnd(',')
                var rest = words.drop(n).joinToString(" ").trim().removePrefix(",").trim()
                val like = Regex("^(?:like|such as|e g|eg|for example|either|as|with|of|options?|choices?)\\s+").find(rest)
                if (!CHOICEY.matches(name) && like == null) continue
                if (like != null) rest = rest.substring(like.value.length)
                if (Regex("^(?:number|date|amount|price|phone|no|of|for|and)\\b").containsMatchIn(rest)) break
                val opts = optionsFrom(rest)
                if (opts.size < 2) break
                if (opts.any { it.split(" ").size > 3 }) break
                val existing = findColumn(plan, name)?.takeIf { it.name.equals(name, true) || matchWords(it.name) == matchWords(name) }
                val synth = if (existing != null) "make ${existing.name} a dropdown with ${opts.joinToString(", ")}" else "add a $name dropdown with ${opts.joinToString(", ")}"
                return dropdownChange(plan, synth, normalise(synth))
            }
        }
        return null
    }

    // ---------- changing an existing app ----------

    fun change(plan: AppPlan, request: String): Result = change(plan, request, 0)

    private fun change(plan: AppPlan, request: String, depth: Int): Result {
        val s = withoutCalculator(hinglishOrder(normalise(request)))
        if (s.isBlank()) return Declined("I didn't hear a change. Try: \"Add a phone number column\".")
        // "include email", "add payment mode (cash or upi)" are columns, not sending mail or taking payments
        val asField = has(s, "column", "columns", "field", "add", "include", "also keep", "record", "note", "track", "need", "कॉलम", "जोड़ो", "ಕಾಲಮ್", "ಸೇರಿಸಿ") ||
            dropdownWords(s).contains("dropdown") || has(s, "payment mode", "payment method", "mode of payment", "options", "choices")
        declineFor(if (asField) s.replace(Regex("e-?mail(?: id)?|mail id|upi|cash|payment (?:mode|method|type)|mode of payment"), " ") else s)?.let { return it }
        // "remove the profit % column and add a new one for profit percent": each part in turn, on the plan the last one left
        val parts = actionParts(s)
        if (parts.size > 1) {
            var cur = plan
            val done = mutableListOf<String>()
            val notDone = mutableListOf<String>()
            parts.forEach { part ->
                when (val r = change(cur, part)) {
                    is Changed -> { cur = r.plan; done += r.changes }
                    is Declined -> notDone += r.reason
                    else -> {}
                }
            }
            if (done.isEmpty()) return Declined(notDone.firstOrNull() ?: "I couldn't match that to a change.")
            return Changed(cur, done + notDone)
        }
        // "replace profit percentage with profit percent based on my expenses", "X की जगह Y", "X ಬದಲು Y"
        (Regex("^(?:please )?(?:replace|swap|substitute) (?:the |my )?(.+?)(?: column| field)? (?:with|by|for|to) (?:a |an |the |new |one )?(?:column |field )?(?:for |of |called |named )?(.+)$").find(s)
            ?: Regex(fold("^(.+?) (?:कॉलम |कालम )?(?:की जगह|के बदले|के स्थान पर) (.+?)(?: कर दो| करो| डालो| जोड़ो| रखो)?$")).find(s)
            ?: Regex(fold("^(.+?) (?:ಕಾಲಮ್ |ಕಾಲಂ )?(?:ಬದಲು|ಬದಲಿಗೆ) (.+?)(?: ಸೇರಿಸಿ| ಹಾಕಿ| ಇಡಿ)?$")).find(s))?.let { m ->
            val old = findColumn(plan, m.groupValues[1].trim())
            val wanted = m.groupValues[2].trim()
            if (!dropdownWords(s).contains("dropdown")) {
                if (old == null) return Declined("There is no \"${m.groupValues[1].trim()}\" column in ${plan.name}. The columns are: ${plan.columns.joinToString { it.name }}.")
                replaced(plan, old, wanted)?.let { return it }
            }
        }
        // "set gst percent default to 18": what each new entry starts with
        defaultChange(plan, s)?.let { return it }
        // "put a drop down", "make item a dropdown with short and t-shirt": a column of choices, not removing anything
        dropdownChange(plan, request, s)?.let { return it }
        everydayChange(plan, request, s, depth)?.let { return it }
        gstChange(plan, s)?.let { return it }

        var p = plan
        val changes = mutableListOf<String>()

        val isRemove = has(s, "remove", "delete", "drop", "take out", "get rid of", "hide", "हटाओ", "हटा दो", "हटाएं", "निकालो", "ತೆಗೆದುಹಾಕಿ", "ತೆಗೆಯಿರಿ", "ತೆಗೆ", "ಅಳಿಸಿ")
        // "change the item column to product", "call the amount column price": a new name, not a new column
        val typeWords = Regex("^(?:a |an )?(?:number|numbers|text|money|amount|date|dropdown|choice|choices|checkbox|tick|yes no|phone)$")
        val renameAs = Regex("^(?:please )?(?:change|call|name) (?:the |my )?(.+?) (?:column|field)(?: name)? (?:to|as|into) (?:a |an )?(.+)$").find(s)
            ?: Regex(fold("^(.+?) (?:कॉलम |कालम )?का नाम (?:बदलकर |बदल कर |बदल के |बदलो |बदल दो )?(.+?)(?: कर दो| करो| रखो| कर दें| कर दीजिए| कीजिए)?$")).find(s)
            ?: Regex(fold("^(.+?) (?:ಕಾಲಮ್ |ಕಾಲಂ )?(?:ಹೆಸರನ್ನು|ಹೆಸರು) (.+?) (?:ಎಂದು|ಅಂತ) (?:ಬದಲಿಸಿ|ಬದಲಾಯಿಸಿ|ಮಾಡಿ|ಇಡಿ)$")).find(s)
            ?: Regex(fold("^(.+?) (?:ಕಾಲಮ್ |ಕಾಲಂ )?(?:ಹೆಸರನ್ನು|ಹೆಸರು) (?:ಬದಲಿಸಿ|ಬದಲಾಯಿಸಿ) (.+)$")).find(s)
            ?.takeIf { !typeWords.matches(it.groupValues[2]) && !dropdownWords(it.groupValues[2]).contains("dropdown") }
        val isRename = has(s, "rename", "नाम बदलो", "ಹೆಸರು ಬದಲಿಸಿ") || renameAs != null
        // "there is no profit percent column": the person is pointing at a column the app lacks
        val missing = Regex("(?:there is|there's|there are|theres) (?:no|not any|one|not a|any) |(?:is|are) (?:missing|not there|not here)$").containsMatchIn(s)
        val isAdd = has(s, "add", "include", "also keep", "put", "जोड़ो", "जोड़ें", "जोड़ दो", "जोड़", "डालो", "चाहिए", "ಸೇರಿಸಿ", "ಸೇರಿಸು")
        val offWords = arrayOf("stop", "no", "off", "remove", "बंद", "हटाओ", "नहीं", "ನಿಲ್ಲಿಸಿ", "ಬೇಡ", "ಆಫ್", "ತೆಗೆ")

        // Each part of "remove the remind column and show similar payments" is its own change:
        // the "remove" belongs to the column, not to the similar entries.
        fun clauseOf(vararg words: String): String? =
            s.split(Regex(fold(" and | but | also |, |; | और | ಮತ್ತು "))).firstOrNull { has(it, *words) }
        val columnWords = arrayOf("column", "columns", "field", "कॉलम", "कालम", "फील्ड", "ಕಾಲಮ್", "ಕಾಲಂ", "ಫೀಲ್ಡ್")
        val remindClause = clauseOf(*REMIND)?.takeUnless { has(it, *columnWords) }
        val recallClause = clauseOf(*RECALL)?.takeUnless { has(it, *columnWords) }
        var alreadyRecall: String? = null

        // reminders
        if (remindClause != null && !(recallClause != null && !has(s, "due", "देय", "ಬಾಕಿ"))) {
            if (has(remindClause, *offWords)) {
                if (p.reminder != null) { p = p.copy(reminder = null); changes += "Reminders turned off" }
            } else {
                val date = p.columns.firstOrNull { c -> c.type == FieldType.DATE && matchWords(c.name).any { w -> w != "date" && has(remindClause, w) } } ?: p.dateColumn
                val mday = monthDay(s)
                if (mday != null) {
                    p = p.copy(reminder = Reminder(date?.key ?: "", 0, mday), recall = false)
                    changes += "Reminder every month on the ${ordinal(mday)}"
                } else if (date == null) return Declined("This app has no date column for reminders yet. Say \"add a due date column\" first.")
                else {
                    val r = Reminder(date.key, daysBefore(s) ?: p.reminder?.daysBefore?.takeIf { p.reminder?.monthDay == 0 } ?: 1)
                    p = p.copy(reminder = r)
                    changes += "Reminder ${r.daysBefore} day(s) before ${date.name}"
                }
            }
        }
        if (has(s, "nfc", "tag", "sticker", "टैग", "स्टिकर", "ಟ್ಯಾಗ್")) {
            val off = has(s, "stop", "off", "remove", "बंद", "हटाओ", "ನಿಲ್ಲಿಸಿ", "ಬೇಡ", "ಆಫ್", "ತೆಗೆ")
            if (p.nfc == off) { p = p.copy(nfc = !off); changes += if (off) "NFC tags turned off" else "Open records with an NFC tag" }
        }
        if (has(s, *LOCK)) {
            val off = has(s, "unlock", "stop", "off", "remove", "बंद", "हटाओ", "ನಿಲ್ಲಿಸಿ", "ಬೇಡ", "ಆಫ್", "ತೆಗೆ")
            if (p.lock == off) { p = p.copy(lock = !off); changes += if (off) "Fingerprint lock removed" else "Fingerprint lock added" }
        }

        if (recallClause != null && p.columns.any { it.type == com.novarise.offgridstudio.data.FieldType.MONEY }) {
            val off = has(recallClause, *offWords)
            if (p.recall == off) { p = p.copy(recall = !off); changes += if (off) "Similar entries turned off" else "Similar entries: shows what you paid before, when, and how often" }
            else alreadyRecall = if (off) "${p.name} doesn't show similar entries." else "${p.name} already shows similar entries: start typing what you paid for, and earlier ones like it appear with the amount and date."
        }
        if (has(s, *SITE)) {
            val off = has(s, "stop", "off", "remove", "delete", "no", "बंद", "हटाओ", "नहीं", "ನಿಲ್ಲಿಸಿ", "ಬೇಡ", "ಆಫ್", "ತೆಗೆ")
            if (p.site == off) { p = p.copy(site = !off); changes += if (off) "Web page removed" else "Web page made from the entries" }
            else if (changes.isEmpty()) return Declined(if (off) "${p.name} has no web page." else "${p.name} already has a web page. Open it from the app.")
        }

        // rename the app
        Regex("(?:rename|call) (?:the |this |my )?app (?:to |as )?(.+)$").find(s)?.let { m ->
            val n = m.groupValues[1].split(" ").take(4).joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
            p = p.copy(name = n); changes += "App renamed to $n"
        }
        // rename a column: "rename item to dress"
        if (isRename && !s.contains(" app ")) {
            (renameAs ?: Regex("rename (?:the )?(.+?)(?: column| field)? (?:to|as) (.+)$").find(s))?.let { m ->
                val col = findColumn(p, m.groupValues[1]) ?: return Declined("There is no \"${m.groupValues[1]}\" column in ${p.name}.")
                val newName = (inEnglish(m.groupValues[2]) ?: m.groupValues[2]).replace(Regex("\\bpercent(age)?\\b"), "%").split(" ").filter { it.isNotBlank() && it !in fillerWords }
                    .mapIndexed { i, w -> if (w.lowercase(Locale.ROOT) in ACRONYMS) w.uppercase(Locale.ROOT) else if (i == 0) w.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } else w }.joinToString(" ")
                p = p.copy(columns = p.columns.map { if (it.key == col.key) it.copy(name = newName) else it })
                changes += "Column ${col.name} renamed to $newName"
            }
        }

        if (isRemove && changes.none { it.contains("off") || it.contains("removed") } && (clauseOf("remove", "delete", "drop", "take out", "get rid of", "hide", "हटाओ", "हटा दो", "हटाएं", "निकालो", "ತೆಗೆದುಹಾಕಿ", "ತೆಗೆಯಿರಿ", "ತೆಗೆ", "ಅಳಿಸಿ")?.let { it != recallClause } ?: true)) {
            val phrase = columnPhrase(s, remove = true)
            val col = phrase?.let { findColumn(p, it) ?: pointedColumn(p, s) }
            if (col == null && changes.isNotEmpty()) {
                // Do the parts we understood; say plainly which column wasn't there.
                changes += "No {} column to remove, the columns stay as they are".replace("{}", phrase?.split(" ")?.joinToString(" ") { w -> w.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } } ?: "such")
            } else if (col == null) {
                alreadyRecall?.let { return Declined(it) }
                val said = phrase?.split(" ")?.filter { it.isNotBlank() && it !in setOf("the", "a", "my", "column", "field") }?.joinToString(" ")?.replaceFirstChar { it.titlecase(Locale.ROOT) }
                if (!said.isNullOrBlank() && said.length <= 30) return Declined("There is no $said column in ${p.name}. Its columns are: ${p.columns.joinToString { it.name }}.")
                return Declined("I couldn't find which column to remove. The columns are: ${p.columns.joinToString { it.name }}.")
            } else {
            if (p.columns.size <= 1) return Declined("An app needs at least one column.")
            if (!p.isTool && col.key == p.titleColumn?.key && p.columns.count { it.type == FieldType.TEXT || it.type == FieldType.CHOICE } <= 1)
                return Declined("${col.name} names each entry in ${p.name}, so it stays. To change it, say \"rename ${col.name} to Product\" or \"make ${col.name} a dropdown with Short and T-shirt\".")
            // Worked-out columns that used it go on without it ("Profit = Sale − Expenses" becomes "Sale"),
            // or are hidden too when nothing is left to work out ("GST = Amount × GST % ÷ 100" without GST %).
            val (left, alsoGone, reworked) = withoutColumn(p.columns, col)
            val goneKeys = alsoGone.map { it.key }.toSet() + col.key
            p = p.copy(
                columns = left,
                totalKey = p.totalKey.takeIf { it !in goneKeys },
                reminder = p.reminder?.takeIf { it.dateKey !in goneKeys },
            )
            changes += "Column ${col.name} hidden (its old entries are kept and come back if you undo)"
            if (alsoGone.isNotEmpty()) changes += "${alsoGone.joinToString(" and ") { it.name }} needed ${col.name}, so ${if (alsoGone.size == 1) "it is" else "they are"} hidden too"
            if (reworked.isNotEmpty()) changes += "${reworked.joinToString(" and ") { it.name }} now worked out without ${col.name}"
            }
        } else if (!isRename) {
            // "add a fingerprint lock", "add a reminder": a feature, already handled above, not a column.
            // Without "add" ("I also need subject", "fees paid by"), only when nothing else was understood.
            val phrase = (if (isAdd) columnPhrase(s, remove = false) else null)
                ?: (if (changes.isEmpty() && alreadyRecall == null) fieldPhrase(s) else null)
            val pieces = phrase?.let { splitFields(withoutTail(withoutLead(it))) }.orEmpty().map { withoutTail(withoutLead(it)) }.filter { it.isNotBlank() }
                .filterNot { has(it, *REMIND) || has(it, *LOCK) || has(it, *SITE) || has(it, *RECALL) || has(it, "nfc", "tag", "sticker", "टैग", "ಟ್ಯಾಗ್") }
            val already = mutableListOf<String>()
            pieces.forEach { said ->
                val piece = inEnglish(said) ?: said
                val (rawName, type) = refineField(piece, condense(piece) ?: classifyField(piece))
                // "profit percent" is the column people know as "Profit %"
                val name = rawName.replace(Regex("(?i)\\s*\\bpercent(age)?\\b"), " %").replace(PCT, " %").replace(Regex("\\s+%"), " %").trim()
                    .replace(Regex("(?i)(?:\\s+(?:based|wise|calculated|auto|automatic|itself|column|field))+$"), "").trim()
                    .let { n -> if (!n.contains('%') && PCT.containsMatchIn(piece) && !Regex("(?i)rate|interest").containsMatchIn(n)) "$n %" else n }
                if (name == "Field") return@forEach
                // Same name, or "Parent phone" already covering "phone"
                val same = p.columns.firstOrNull { it.name.equals(name, true) || ((it.type == type || type == FieldType.TEXT) && (matchWords(it.name) == matchWords(name) || (matchWords(name).isNotEmpty() && matchWords(it.name) - setOf("loss", "total") == matchWords(name)))) }
                    ?: p.columns.firstOrNull { it.type == type && type != FieldType.TEXT && type != FieldType.CHECK && it.name.lowercase(Locale.ROOT).endsWith(" " + name.lowercase(Locale.ROOT)) }
                if (same != null) { already += same.name; return@forEach }
                if (!isAdd && !missing && normalise(p.name).split(" ").any { w -> w.length >= 4 && normalise(piece).startsWith(w.take(5)) }) return@forEach
                // "add remaining", "add profit percentage": worked out from the columns already there, when it can be
                var f = Formula.guess(name, p.columns)
                // "how many shirts are remaining" in a sales register: its Quantity is what was sold, so add the stock
                // it comes out of and work Remaining out from the two
                if (f == null && Regex("(?i)remaining|left|available").containsMatchIn(name) && p.columns.none { Regex("(?i)\\bstock\\b").containsMatchIn(it.name) }) {
                    val out = p.columns.firstOrNull { it.type == FieldType.NUMBER && it.formula == null && Regex("(?i)sold|quantity|qty|count|pieces").containsMatchIn(it.name) }
                    if (out != null) {
                        val stock = Column(Column.keyFor("Stock", p.columns.map { it.key }), "Stock", FieldType.NUMBER)
                        p = p.copy(columns = p.columns + stock)
                        changes += "New column: Stock (${FieldType.NUMBER.label})"
                        f = "${stock.key} - ${out.key}"
                    }
                }
                // "profit percent based on my expenses": profit is what comes in less what was spent, as a % of what was spent.
                // Missing parts are added as boxes to fill: Expenses, and Profit worked out from them.
                val pct = Formula.isPercentName(name)
                if (f == null && type != FieldType.DATE && type != FieldType.PHONE && type != FieldType.CHECK && Regex("(?i)profit|margin|markup|mark up|earning|gain|loss|मुनाफ|लाभ|फायद|प्रॉफिट|प्रोफिट|ಲಾಭ|ಪ್ರಾಫಿಟ್").containsMatchIn(name + " " + piece)) {
                    val basis = basisOf(s) ?: "expense"
                    fun moneyLike(vararg w: String, except: String? = null) = p.columns.firstOrNull { c -> c.type == FieldType.MONEY && c.key != except &&
                        !Formula.isPercentName(c.name) && matchWords(c.name).any { h -> w.any { sameWord(h, it) } } }
                    fun addInput(n: String): Column {
                        val c = Column(Column.keyFor(n, p.columns.map { it.key }), n, FieldType.MONEY)
                        val at = p.columns.indexOfFirst { it.formula != null }.takeIf { it >= 0 } ?: p.columns.size
                        p = p.copy(columns = p.columns.take(at) + c + p.columns.drop(at))
                        changes += "New column: $n (${FieldType.MONEY.label})"
                        return c
                    }
                    val onSales = basis.startsWith("sale") || basis in setOf("selling price", "income", "revenue", "amount")
                    val expenseList = p.columns.any { it.name == "Spent on" }
                    val spent = (if (expenseList) p.columns.firstOrNull { it.name == "Amount" && it.formula == null } else null) ?: moneyLike("expense", "expenditure", "cost", "buying", "purchase", "spent", "investment")?.takeIf { it.formula == null }
                        ?: addInput(if (basis.startsWith("cost")) "Cost" else "Expenses")
                    val earned = (if (expenseList) moneyLike("income", "earning", "sale", except = spent.key) ?: addInput("Income") else null)
                        ?: moneyLike("selling", "sale", "income", "revenue", "price", "amount", "earning", except = spent.key)?.takeIf { it.formula == null }
                        ?: moneyLike("selling", "sale", "income", "revenue", "price", "amount", except = spent.key)
                        ?: addInput("Sale amount")
                    val profit = if (!pct) null else p.columns.firstOrNull { it.formula != null && !Formula.isPercentName(it.name) && Regex("(?i)profit").containsMatchIn(it.name) }
                        ?: Column(Column.keyFor("Profit", p.columns.map { it.key }), "Profit", FieldType.MONEY, formula = "${earned.key} - ${spent.key}").also { c ->
                            p = p.copy(columns = p.columns + c)
                            changes += "New column: Profit, worked out by itself (${Formula.readable(p, c)})"
                        }
                    f = if (pct) "${profit!!.key} / ${if (onSales) earned.key else spent.key} * 100" else if (Regex("(?i)loss|नुकसान|घाटा|ನಷ್ಟ").containsMatchIn(name) && !Regex("(?i)profit").containsMatchIn(name)) "${spent.key} - ${earned.key}" else "${earned.key} - ${spent.key}"
                }
                val t = when {
                    f == null && Formula.isPercentName(name) && type != FieldType.DATE -> FieldType.NUMBER
                    f == null -> type
                    Formula.isPercentName(name) -> FieldType.NUMBER
                    Regex("(?i)remaining|left|stock|available").containsMatchIn(name) -> FieldType.NUMBER
                    else -> FieldType.MONEY
                }
                val col = Column(Column.keyFor(name, p.columns.map { it.key }), name, t, formula = f)
                p = p.copy(columns = p.columns + col)
                if (t == FieldType.MONEY && p.totalKey == null) p = p.copy(totalKey = col.key)
                changes += if (f != null) "New column: $name, worked out by itself (${Formula.readable(p, col)})" else "New column: $name (${t.label})"
            }
            if (changes.isEmpty() && already.isNotEmpty()) return Declined("${p.name} already has a ${already.first()} column.")
        }
        // "show how much is pending": the total is already on the app screen
        if (changes.isEmpty() && p.totalKey != null && has(s, "how much", "pending", "outstanding", "कितना बाकी", "कितना", "ಎಷ್ಟು ಬಾಕಿ", "ಎಷ್ಟು")) {
            val t = p.columns.firstOrNull { it.key == p.totalKey }
            if (t != null) return Declined("${p.name} already shows the total of ${t.name} at the top of its list.")
        }
        if (has(s, "total", "sum", "कुल", "टोटल", "ಒಟ್ಟು") && !isRemove && changes.none { it.startsWith("New column") }) {
            val col = columnPhrase(s, remove = false)?.let { findColumn(p, it) }?.takeIf { it.type == FieldType.MONEY }
                ?: p.columns.firstOrNull { it.type == FieldType.MONEY }
            if (col != null && p.totalKey != col.key) { p = p.copy(totalKey = col.key); changes += "Total of ${col.name}" }
        }

        // "add expiry date and remind me 3 days before expiry": the reminder goes on the date just added
        if (remindClause != null && p.reminder != null) {
            p.columns.firstOrNull { c -> c.type == FieldType.DATE && c.key != p.reminder!!.dateKey && plan.columns.none { it.key == c.key } &&
                matchWords(c.name).any { w -> w != "date" && has(remindClause, w) } }?.let { c ->
                val old = p.column(p.reminder!!.dateKey)?.name
                p = p.copy(reminder = p.reminder!!.copy(dateKey = c.key))
                changes.replaceAll { if (old != null && it.startsWith("Reminder ")) it.replace(" before $old", " before ${c.name}") else it }
            }
        }
        if (changes.none { it.contains("worked out") } && !isRemove) workedOut(p, s)?.let { (np, said) ->
            // a plain box just added for it becomes the worked-out one: say it once
            p = np; changes.removeAll { c -> said.any { w -> c.startsWith("New column: " + w.substringBefore(",") + " (") } }; changes += said }

        alreadyRecall?.let { if (changes.isEmpty()) return Declined(it) }
        if (changes.isEmpty()) return Declined(
            "I couldn't match that to a change. You can say things like \"add a phone number column\", \"remove the item column\", \"remind me 2 days before due\" or \"lock it with fingerprint\"."
        )
        return Changed(p, changes)
    }

    private val countWords = setOf("number", "no", "count", "many", "much", "quantity", "qty")
    private val statusWords = listOf("remaining", "left", "balance", "pending", "available", "sold", "returned", "delivered", "damaged", "used", "stock")
    private val talkWords = setOf(
        "make", "do", "add", "made", "additional", "extra", "another", "one", "more", "change", "changes", "update", "where", "which", "that",
        "what", "there", "here", "this", "these", "those", "are", "is", "was", "were", "be", "will", "would", "should", "can", "could", "how",
        "show", "shows", "showing", "see", "tell", "tells", "keep", "track", "know", "write", "note", "record", "enter", "i", "we", "me", "us",
        "want", "need", "so", "then", "just", "like", "about", "of", "a", "an", "the", "my", "for", "to", "it", "in", "and", "also", "please",
        "column", "field", "new", "with", "all", "each", "every", "still", "yet", "now",
    )

    /**
     * A long spoken request names a short column: "make additional change where number of shirts are remaining"
     * -> "Shirts Remaining" (a number). The instruction words around it are dropped; at most three words are kept.
     * Short phrases ("phone number", "late fine") are left to classifyField as before.
     */
    private fun condense(piece: String): Pair<String, FieldType>? {
        val words = normalise(piece).split(" ").filter { it.isNotBlank() }
        if (words.size <= 3 || words.any { w -> w.any { isIndic(it) } }) return null
        val status = statusWords.firstOrNull { it in words }
        val counted = words.any { it in countWords }
        val content = words.filter { it !in talkWords && it !in countWords && it != status }
        if (status != null) {
            val subject = content.filter { it !in setOf("amount", "money", "rupees", "rs", "value", "total") }.takeLast(2)
            val name = titleCase(subject + status)
            val money = words.any { it in setOf("amount", "money", "rupees", "rs", "price", "fee", "fees", "payment") }
            return name to if (money) FieldType.MONEY else FieldType.NUMBER
        }
        if (content.isEmpty()) return "Field" to FieldType.TEXT
        val short = content.take(3).joinToString(" ")
        val (name, type) = classifyField(short)
        return name to if (counted && type == FieldType.TEXT) FieldType.NUMBER else type
    }

    /**
     * What comes after the column's name says how it is worked out, not what it is called:
     * "profit percent let it calculate by itself based on my expenses" -> "profit percent".
     */
    /** Hinglish puts the verb last: "expenses ke hisaab se profit percent add" -> "add profit percent based on expenses". */
    private fun hinglishOrder(s: String): String {
        if (s.any { isIndic(it) }) return s
        return s.split(" and ").joinToString(" and ") { c0 ->
            val c = c0.trim()
            Regex("^(.+?) (?:ki|ke|ka) (?:jagah|jaga|badle|badley) (.+?)(?: add| karo| kar do| rakho)?$").find(c)?.let { return@joinToString "replace ${it.groupValues[1]} with ${it.groupValues[2]}" }
            Regex("^(.+?)(?: column| field)? (?:ka|ki|ke) (?:naam|name) (?:badal ?kar |badal ke |badal do |badlo )?(.+?)(?: kar do| karo| rakho| kardo)?$").find(c)?.let { return@joinToString "rename ${it.groupValues[1]} to ${it.groupValues[2]}" }
            Regex("^(.+?) (?:ke|ki|ka) (?:hisaab|hisab|hisaap|anusar|anusaar|aadhar par|adhar par|base par|basis par) (?:se )?(.+?) (add|remove|delete)$").find(c)?.let { return@joinToString "${it.groupValues[3]} ${it.groupValues[2]} based on ${it.groupValues[1]}" }
            Regex("^(.+?) (add|remove|delete)$").find(c)?.takeIf { m -> m.groupValues[1].split(" ").first() !in setOf("add", "remove", "delete", "rename", "replace", "and", "please") }
                ?.let { return@joinToString "${it.groupValues[2]} ${it.groupValues[1]}" }
            c
        }
    }

    /** Hindi and Kannada say how it is worked out first: "मेरे खर्चे के हिसाब से मुनाफा प्रतिशत" -> "मुनाफा प्रतिशत". */
    private val LEAD = Regex(fold("^.*?(?:के हिसाब से|के हिसाब|के अनुसार|के आधार पर|आधार पर|ಆಧಾರದ ಮೇಲೆ|ಆಧಾರದಲ್ಲಿ|ಆಧಾರದಲ್ಲಿ|ಪ್ರಕಾರ)\\s+"))
    private fun withoutLead(t: String): String = LEAD.replace(t, "").trim().ifEmpty { t }

    private val nameFiller = (fillerWords + listOf("मेरे", "मेरा", "मेरी", "अपने", "नई", "नए", "वाला", "वाली", "ನನ್ನ", "ಒಂದು")).map { fold(it) }.toSet()

    /** A column name said in Hindi or Kannada, in the English the app's names use: "मुनाफा प्रतिशत" -> "profit percent", "ಕಾಸ್ಟ್ ಪ್ರೈಸ್" -> "cost price". */
    private fun inEnglish(piece: String): String? {
        if (piece.none { isIndic(it) }) return null
        val out = fold(piece).replace(PCT, " percent ").split(" ").filter { it.isNotBlank() && it !in nameFiller }.map { w ->
            if (w.none { isIndic(it) }) w else saidAs(if (w.any { isKannada(it) }) kannadaStem(withoutEnding(w)) else w) ?: return null
        }
        return out.joinToString(" ").ifBlank { null }
    }

    /** The English word a Hindi or Kannada word stands for. */
    private fun saidAs(w: String): String? = spokenAs.entries.firstOrNull { (_, said) ->
        said.any { w == it || (it.any { c -> isKannada(c) } && w == kannadaStem(it)) || (it.length >= 3 && w.startsWith(it)) || (w.length >= 3 && it.any { c -> isKannada(c) } && kannadaStem(it).startsWith(w)) }
    }?.key

    private val TAIL = Regex(fold("\\s+(?:based on|base on|based|depending on|depends on|according to|calculated|calculate|calculates|calculating|computed|compute|" +
        "worked out|work out|works out|automatically|automatic|auto|by itself|on its own|itself|let it|let the|let that|that|which|so that|so it|using|from my|" +
        "from the|out of|with respect to|over my|against my|wrt|on my|of my|for my|in percent of|as percent of|आधार|के हिसाब|के अनुसार|अपने आप|खुद|जो|मेरे खर्च|ಆಧಾರ|ತಾನೇ|ಸ್ವಯಂ|ನನ್ನ ಖರ್ಚ)\\b.*$"))
    private fun withoutTail(t: String): String = t.replace(TAIL, "").trim()

    /**
     * The columns left when [col] goes: formulas using it count it as 0; one that then always comes to 0 or can't
     * be worked out goes too, and so on down the chain.
     */
    private fun withoutColumn(cols: List<Column>, col: Column): Triple<List<Column>, List<Column>, List<Column>> {
        var left = cols.filter { it.key != col.key }
        val gone = mutableListOf(col)
        val reworked = LinkedHashMap<String, Column>()
        var again = true
        while (again) {
            again = false
            left.firstOrNull { c -> c.formula != null && gone.any { g -> Regex("\\b${Regex.escape(g.key)}\\b").containsMatchIn(c.formula) } }?.let { c ->
                var f = c.formula!!
                gone.forEach { g -> f = f.replace(Regex("\\b${Regex.escape(g.key)}\\b"), "0") }
                val trial = left.map { if (it.key == c.key) it.copy(formula = f) else it }
                val plan = AppPlan(name = "", columns = trial)
                val results = listOf("3", "7").map { v ->
                    Formula.live(plan, trial.filter { it.formula == null }.associate { it.key to v })[c.key].orEmpty()
                }
                if (results.any { it.isBlank() } || results.all { it.toDoubleOrNull() == 0.0 }) {
                    left = left.filter { it.key != c.key }; gone += c; reworked.remove(c.key)
                } else {
                    left = trial; reworked[c.key] = c
                }
                again = true
            }
        }
        return Triple(left, gone.drop(1), reworked.values.toList())
    }

    /**
     * "replace expenses with cost price": the new column takes the old one's place, and what was worked out from the
     * old one is now worked out from the new one, so nothing that depended on it breaks.
     */
    private fun replaced(plan: AppPlan, old: Column, wanted: String): Result? {
        // added as if the old one were already gone, so "Profit % Based" doesn't count as the "Profit %" asked for
        val at0 = plan.columns.indexOfFirst { it.key == old.key }
        val without = plan.copy(columns = plan.columns.filter { it.key != old.key })
        val added = change(without, "add $wanted")
        val (after, target, said) = when (added) {
            is Changed -> Triple(added.plan, added.plan.columns.lastOrNull { c -> plan.columns.none { it.key == c.key } }, added.changes)
            else -> Triple(without, findColumn(without, withoutTail(wanted)) ?: return null, emptyList())
        }
        target ?: return null
        val base = after.copy(columns = after.columns.take(at0) + old + after.columns.drop(at0))
        val swap = Regex("\\b${Regex.escape(old.key)}\\b")
        var cols = base.columns
        val moved = old.formula == null && target.formula == null && cols.any { c -> c.formula?.let { swap.containsMatchIn(it) } == true }
        if (moved) cols = cols.map { c -> c.formula?.let { c.copy(formula = it.replace(swap, target.key)) } ?: c }
        // a new box to fill sits where the old one was
        if (added is Changed && target.formula == null) {
            val at = cols.indexOfFirst { it.key == old.key }
            cols = cols.filter { it.key != target.key }.let { it.take(at) + target + it.drop(at) }
        }
        val (left, alsoGone, _) = withoutColumn(cols, old)
        val goneKeys = alsoGone.map { it.key }.toSet() + old.key
        val p = base.copy(columns = left, totalKey = base.totalKey?.let { if (it == old.key) target.key.takeIf { target.type == FieldType.MONEY } else it.takeIf { k -> k !in goneKeys } },
            reminder = base.reminder?.takeIf { it.dateKey !in goneKeys })
        val notes = mutableListOf("Column ${old.name} replaced by ${target.name} (its old entries are kept and come back if you undo)")
        notes += said
        if (moved) notes += "Worked out from ${target.name} instead of ${old.name}"
        if (alsoGone.isNotEmpty()) notes += "${alsoGone.joinToString(" and ") { it.name }} needed ${old.name}, so ${if (alsoGone.size == 1) "it is" else "they are"} hidden too"
        return Changed(p, notes)
    }

    /** What a worked-out column is measured against: "based on my expenses" -> "expense". */
    private fun basisOf(s: String): String? = Regex("(?:based on|base on|on|from|using|over|against|of|to|by) (?:my |the |our |total |all )?" +
        "(expenses?|expenditure|costs?|cost price|buying price|purchase(?: price)?|investment|spend(?:ing)?|spent|sales?|selling price|income|revenue|amount)")
        .find(s)?.groupValues?.get(1)
        ?: Regex(fold("(खर्च|ख़र्च|ಖರ್ಚ|ವೆಚ್ಚ|लागत|ಕಾಸ್ಟ್|बिक्री|सेल|ಮಾರಾಟ)\\S* (?:के |की |का )?(?:हिसाब|अनुसार|आधार|पर|ಆಧಾರ|ಪ್ರಕಾರ|ಮೇಲೆ)")).find(s)?.groupValues?.get(1)?.let { w ->
            when { w in listOf("लागत", "ಕಾಸ್ಟ್").map { fold(it) } -> "cost"; w in listOf("बिक्री", "सेल", "ಮಾರಾಟ").map { fold(it) } -> "sale"; else -> "expense" }
        }

    /** "remove the profit column and add a profit percent column" is two changes, done one after the other. */
    private val ACTIONS = arrayOf("remove", "delete", "drop", "take out", "get rid of", "hide", "add", "include", "also keep", "insert", "rename", "replace", "swap", "set", "default",
        "डिफ़ॉल्ट", "डिफॉल्ट", "ಡೀಫಾಲ್ಟ್", "हटाओ", "हटा दो", "हटाएं", "निकालो", "जोड़ो", "जोड़ें", "जोड़ दो", "डालो", "नाम बदलो",
        "ತೆಗೆದುಹಾಕಿ", "ತೆಗೆಯಿರಿ", "ತೆಗೆ", "ಅಳಿಸಿ", "ಸೇರಿಸಿ", "ಸೇರಿಸು", "ಹೆಸರು ಬದಲಿಸಿ")
    private fun actionParts(s: String): List<String> {
        val out = mutableListOf<String>()
        s.split(Regex(fold(" and then | and also | and | then | also |, |; | और फिर | और | फिर | ಮತ್ತು | ನಂತರ | ಆಮೇಲೆ "))).map { it.trim() }.filter { it.isNotEmpty() }.forEach { piece ->
            if (out.isNotEmpty() && !has(dropdownWords(piece), *ACTIONS)) out[out.size - 1] = out.last() + " and " + piece else out += piece
        }
        // only a real split when every part asks for something; "add name and phone" stays one
        return if (out.size > 1 && out.all { has(dropdownWords(it), *ACTIONS) }) out else listOf(s)
    }

    /** The words naming the column in "add a phone number column" / "फोन नंबर का कॉलम जोड़ो". */
    private fun columnPhrase(s: String, remove: Boolean): String? {
        val verbs = if (remove) "remove|delete|drop|take out|get rid of|hide" else "add|include|also keep|put|insert|create|make"
        Regex("(?:$verbs)(?: up| in| on| back| out)? (?:a |an |the |one more |another |one )?(?:new |extra |additional |separate |more |seperate )?" +
            "(?:(?:column|field|box)s? (?:for|of|called|named|showing|that shows|which shows|to show|to calculate|to work out|to find|as|with|where) (?:the |a |an |my |our )?)?" +
            "(.+?)(?: column| field| as a column|$)").find(s)?.let { m ->
            val t = withoutTail(m.groupValues[1].trim().split(Regex(" (?:to|in|from|into) (?:the |this |my )?(?:app|list|calculator|form)")).first().trim())
            if (t.isNotEmpty() && t !in setOf("column", "field", "new", "a", "it")) return t
        }
        Regex(fold("(.+?) (?:का|की|के) (?:नया |नई |नए |एक )?(?:कॉलम|कालम|फील्ड)")).find(s)?.let { return it.groupValues[1].trim() }
        Regex(fold("(?:कॉलम|कालम) (.+?) (?:जोड़|हटा)")).find(s)?.let { return it.groupValues[1].trim() }
        val hiVerb = if (remove) "(?:हटाओ|हटा दो|हटाएं|निकालो)" else "(?:जोड़ो|जोड़ें|जोड़ दो|डालो)"
        Regex(fold("(.+?) (?:भी )?$hiVerb")).find(s)?.let { return it.groupValues[1].trim() }
        Regex(fold("(.+?) (?:ಹೊಸ |ಒಂದು )?(?:ಕಾಲಮ್|ಕಾಲಂ|ಫೀಲ್ಡ್)")).find(s)?.let { return it.groupValues[1].trim() }
        val knVerb = if (remove) "(?:ತೆಗೆದುಹಾಕಿ|ತೆಗೆಯಿರಿ|ತೆಗೆ|ಅಳಿಸಿ)" else "(?:ಸೇರಿಸಿ|ಸೇರಿಸು)"
        Regex(fold("(.+?) (?:ಸಹ |ಕೂಡ )?$knVerb")).find(s)?.let { return it.groupValues[1].trim() }
        return null
    }

    /** A field asked for without "add": "I also need subject", "a column for late fine", "who paid the fee", "fees paid by". */
    private fun fieldPhrase(s: String): String? {
        val strip = { t: String -> t.trim().replace(Regex("\\s+(?:column|field|too|also|please|as well)$"), "").trim() }
        if (has(s, "who paid", "paid by", "किसने", "ಯಾರು")) return "paid by"
        // "there is no profit percent column", "profit column is missing": add it
        Regex("(?:there is|there's|there are|theres) (?:no |not any |one |not a |any )?(.+?)(?: column| field)?(?: here| in it| in this)?$").find(s)
            ?.let { return it.groupValues[1].trim() }
        Regex("^(.+?)(?: column| field)? (?:is|are) (?:missing|not there|not here)$").find(s)?.let { return it.groupValues[1].trim() }
        // "make a change where the number of shirts are remaining", "show how many shirts are left"
        Regex("(?:number of|how many|count of) (?:the |my )?([\\p{L}-]+(?: [\\p{L}-]+)??) (?:are |is |were |was |got )?(remaining|left|sold|pending|available|in stock)\\b").find(s)
            ?.let { return "${it.groupValues[1]} ${it.groupValues[2]}" }
        Regex("(?:column|field|place|space|option|box) (?:for|of|called|named|to (?:write|note|enter|record|add)) (?:the |a |an )?(.+)").find(s)?.let { return strip(it.groupValues[1]) }
        Regex("(?:^|\\s)(?:i (?:also )?(?:need|want)|we (?:also )?need|need|want|track|record|note down|store|capture|keep track of|save|write down)(?: to (?:know|see|track|record|note|add|write|enter|keep))? (?:a |an |the |their |his |her |each |every )?(.+)").find(s)?.let {
            val t = strip(it.groupValues[1])
            if (t.isNotEmpty() && t.split(" ").size <= 6) return t
        }
        // A bare noun phrase: "late fine", "section", "fees paid by". Not a question or another kind of request.
        val words = s.split(" ").filter { it.isNotBlank() }
        val notField = setOf("show", "how", "what", "why", "when", "where", "can", "could", "is", "are", "do", "does", "make", "change", "open", "see", "hello", "hi", "thanks", "thank", "ok", "okay", "yes", "no")
        if (words.size in 1..4 && words.none { it in notField } && words.any { it.length >= 3 || it.any { c -> isIndic(c) } }) return strip(s)
        return null
    }

    /** "guardian name and phone" -> "guardian name", "guardian phone"; "class, section and roll number" -> three. */
    private fun splitFields(phrase: String): List<String> {
        val parts = phrase.split(Regex(" and | & |, | और | ಮತ್ತು | ಹಾಗೂ ")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size <= 1) return parts
        // whose field it is carries over: "guardian name and phone"
        val owner = parts.first().split(" ").firstOrNull { it in owners }
        val withOwner = parts.mapIndexed { i, t -> if (i > 0 && owner != null && t.split(" ").none { it in owners }) "$owner $t" else t }
        // what it is carries back: "morning and evening litres", "opening and closing stock"
        val last = withOwner.last().split(" ")
        if (last.size >= 2 && last.first() in LIST_CARRY && withOwner.dropLast(1).all { it.split(" ").size == 1 && it in LIST_CARRY })
            return withOwner.dropLast(1).map { "$it ${last.drop(1).joinToString(" ")}" } + withOwner.last()
        return withOwner
    }

    private val LOCK = arrayOf("fingerprint", "lock", "password", "फिंगरप्रिंट", "लॉक", "ಬೆರಳಚ್ಚು", "ಫಿಂಗರ್‌ಪ್ರಿಂಟ್", "ಲಾಕ್")

    /** Words that all mean "%": "percent", "percentage", "pct", "प्रतिशत", "ಶೇಕಡಾ". */
    private val PCT = Regex(fold("%|\\bper ?cent(?:age)?s?\\b|\\bpct\\b|परसेंटेज|पर्सेंटेज|प्रतिशत|पर्सेंट|परसेंट|फीसदी|फ़ीसदी|ಪರ್ಸೆಂಟೇಜ್|ಪರ್ಸೆಂಟೆಜ್|ಶೇಕಡಾ|ಶೇಕಡ|ಪರ್ಸೆಂಟ್"))
    private val matchFiller = (fillerWords + listOf("the", "a", "an", "my", "our", "this", "that", "column", "columns", "field", "fields", "box",
        "based", "on", "of", "for", "in", "to", "with", "entry", "value", "please", "one", "wala", "wali", "vala", "only", "called", "named",
        "वाला", "वाली", "ವಾಲಾ")).map { fold(it) }.toSet()

    /** A column name or a spoken phrase as comparable words: "Profit % Based" and "profit percentage" both give [profit, percent]. */
    private fun matchWords(x: String): List<String> =
        normalise(fold(x.lowercase(Locale.ROOT)).replace(PCT, " percent ")).split(" ")
            .filter { it.isNotBlank() && it !in matchFiller && it.any { c -> c.isLetterOrDigit() } }
            .map { w -> if (w.any { isKannada(it) }) kannadaStem(withoutEnding(w)) else if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w }
            .map { w -> if (w.any { isIndic(it) }) saidAs(w) ?: w else w }

    /** Hindi and Kannada words for the words column names are made of, so "मुनाफा प्रतिशत" finds "Profit %". */
    private val spokenAs: Map<String, List<String>> by lazy { mapOf(
        "profit" to listOf("मुनाफा", "मुनाफे", "मुनाफ़ा", "लाभ", "प्रॉफिट", "प्रोफिट", "प्रॉफ़िट", "फायदा", "फ़ायदा", "ಲಾಭ", "ಪ್ರಾಫಿಟ್", "ಪ್ರಾಫಿಟ"),
        "loss" to listOf("नुकसान", "घाटा", "ನಷ್ಟ"),
        "expense" to listOf("खर्चा", "खर्चे", "खर्च", "ख़र्च", "एक्सपेंस", "ಖರ್ಚು", "ಖರ್ಚ", "ವೆಚ್ಚ"),
        "cost" to listOf("लागत", "कॉस्ट", "कास्ट", "ಕಾಸ್ಟ್"),
        "total" to listOf("कुल", "टोटल", "ಒಟ್ಟು", "ಟೋಟಲ್"),
        "amount" to listOf("रकम", "राशि", "अमाउंट", "ಮೊತ್ತ", "ಅಮೌಂಟ್"),
        "sale" to listOf("बिक्री", "सेल", "बिका", "बिके", "ಮಾರಾಟ"),
        "sold" to listOf("बेचा", "बेचे", "ಮಾರಿದ"),
        "stock" to listOf("स्टॉक", "माल", "ಸ್ಟಾಕ್"),
        "remaining" to listOf("बचा", "बचे", "बाकी", "ಉಳಿದ", "ಉಳಿದಿರುವ", "ಬಾಕಿ"),
        "price" to listOf("कीमत", "दाम", "भाव", "प्राइस", "मूल्य", "ಬೆಲೆ", "ದರ", "ಪ್ರೈಸ್"),
        "phone" to listOf("फोन", "फ़ोन", "मोबाइल", "ಫೋನ್", "ಮೊಬೈಲ್"),
        "name" to listOf("नाम", "ಹೆಸರು", "ಹೆಸರ"),
        "date" to listOf("तारीख", "तारीख़", "दिनांक", "डेट", "ದಿನಾಂಕ", "ತಾರೀಖು", "ಡೇಟ್"),
        "gst" to listOf("जीएसटी", "ಜಿಎಸ್ಟಿ", "ಜಿ ಎಸ್ ಟಿ"),
        "tax" to listOf("टैक्स", "कर", "ತೆರಿಗೆ", "ಟ್ಯಾಕ್ಸ್"),
        "item" to listOf("आइटम", "सामान", "चीज", "ಐಟಂ", "ವಸ್ತು"),
        "quantity" to listOf("मात्रा", "संख्या", "गिनती", "ಸಂಖ್ಯೆ", "ಪ್ರಮಾಣ"),
        "paid" to listOf("जमा", "दिया", "ಪಾವತಿ", "ಕಟ್ಟಿದ"),
        "address" to listOf("पता", "ವಿಳಾಸ"),
        "discount" to listOf("डिस्काउंट", "छूट", "ಡಿಸ್ಕೌಂಟ್", "ರಿಯಾಯಿತಿ"),
        "product" to listOf("प्रोडक्ट", "प्रॉडक्ट", "उत्पाद", "ಪ್ರಾಡಕ್ಟ್", "ಉತ್ಪನ್ನ"),
        "customer" to listOf("ग्राहक", "कस्टमर", "ಗ್ರಾಹಕ", "ಕಸ್ಟಮರ್"),
        "margin" to listOf("मार्जिन", "ಮಾರ್ಜಿನ್"),
        "selling" to listOf("बिक्री मूल्य", "सेलिंग", "ಸೆಲ್ಲಿಂಗ್"),
        "note" to listOf("नोट", "टिप्पणी", "ಟಿಪ್ಪಣಿ", "ನೋಟ್"),
        "fee" to listOf("फीस", "शुल्क", "ಫೀಸ್", "ಶುಲ್ಕ"),
        "advance" to listOf("एडवांस", "अग्रिम", "ಅಡ್ವಾನ್ಸ್", "ಮುಂಗಡ"),
        "balance" to listOf("बैलेंस", "ಬ್ಯಾಲೆನ್ಸ್"),
    ).mapValues { (_, v) -> v.map { fold(it) } } }

    private val ownerish = setOf("customer", "client", "student", "parent", "guardian", "mobile", "number", "no", "total", "my", "shop", "worker", "staff", "person")
    private fun sameWord(a: String, b: String) = a == b || (a.length >= 4 && b.length >= 4 && (a.startsWith(b) || b.startsWith(a)))

    /**
     * The column a spoken phrase names. Exact names first, then by words: every word said is in the column's name
     * ("total" -> "Total with GST") or every word of the name was said ("profit percent based on expenses" -> "Profit %").
     * The closest wins, so "profit" picks "Profit" over "Profit %".
     */
    private fun findColumn(plan: AppPlan, phrase: String): com.novarise.offgridstudio.data.Column? {
        fun key(x: String) = normalise(x.replace("%", " percent")).replace(Regex("\\s+"), " ").trim()
        val p = key(phrase)
        plan.columns.firstOrNull { key(it.name) == p }?.let { return it }
        val want = matchWords(phrase)
        if (want.isNotEmpty()) {
            plan.columns.firstOrNull { matchWords(it.name) == want }?.let { return it }
            val best = plan.columns.mapNotNull { c ->
                val have = matchWords(c.name)
                if (have.isEmpty()) return@mapNotNull null
                val said = want.count { w -> have.any { sameWord(w, it) } }
                val named = have.count { h -> want.any { sameWord(h, it) } }
                if (said == 0 || (said < want.size && named < have.size)) return@mapNotNull null
                // "profit after gst" is not "GST": extra words said must only say whose it is
                val extra = want.filter { w -> have.none { sameWord(w, it) } }
                if (extra.isNotEmpty() && (have.size < 2 || extra.size > 1) && !extra.all { it in ownerish }) return@mapNotNull null
                c to (said + named) * 10 - (have.size - named) * 3 - (want.size - said) * 2
            }.maxByOrNull { it.second }
            if (best != null) return best.first
        } else plan.columns.firstOrNull { p.contains(key(it.name)) }?.let { return it }
        val (name, _) = classifyField(p)
        return plan.columns.firstOrNull { it.name.equals(name, true) } ?: personColumn(plan, phrase)
    }
}
