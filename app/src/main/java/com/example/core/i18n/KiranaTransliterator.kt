package com.example.core.i18n

/**
 * Offline phonetic transliterator & regional Kirana synonym matcher supporting
 * Devanagari (Hindi/Marathi), Odia, Bengali, Gujarati, Gurmukhi (Punjabi),
 * Tamil, Telugu, Kannada, Malayalam, and Romanized Hinglish/regional queries.
 */
object KiranaTransliterator {

  private val commodityGroups: List<Set<String>> = listOf(
    setOf("rice", "chawal", "chaaval", "chaul", "tandul", "bhat", "arisi", "biyyam", "akki", "ari", "चावल", "तांदूळ", "ଚାଉଳ", "চাল", "ચોખા", "ਚੌਲ", "அரிசி", "బియ్యం", "ಅಕ್ಕಿ", "അരി"),
    setOf("wheat", "atta", "aata", "gehun", "gahu", "gom", "gothumai", "godhuma", "godhi", "gothambu", "आटा", "गहू", "अटा", "ଅଟା", "আটা", "લોટ", "ਆਟਾ", "கோதுமை", "గోధుమ", "ಗೋಧಿ", "ഗോതമ്പ്"),
    setOf("sugar", "cheeni", "chini", "sakkar", "shakkar", "chini", "khand", "sarkarai", "chekkera", "sakkare", "panchasara", "चीनी", "साखर", "ଚିନି", "চিনি", "ખાંડ", "ਖੰਡ", "சர்க்கரை", "చక్కెర", "ಸಕ್ಕರೆ", "പഞ്ചസാര"),
    setOf("oil", "tel", "tail", "ennai", "nune", "enne", "enna", "mustard", "sunflower", "तेल", "तेल", "ତେಲ", "তেল", "તેલ", "ਤੇਲ", "எண்ணெய்", "నూనె", "ಎಣ್ಣೆ", "എണ്ണ"),
    setOf("milk", "doodh", "dudh", "kshira", "paal", "palu", "haalu", "paal", "दूध", "दूध", "କ୍ଷୀର", "দুধ", "દૂધ", "ਦੁੱਧ", "பால்", "పాలు", "ಹಾಲು", "പാൽ"),
    setOf("salt", "namak", "mith", "luna", "nun", "meethu", "lavan", "uppu", "नमक", "मीठ", "ଲୁଣ", "নুন", "મીઠું", "ਲੂಣ", "உப்பு", "ఉప్పు", "ಉಪ್ಪು", "ഉപ്പ്"),
    setOf("lentil", "lentils", "dal", "daal", "toor", "tuvar", "moong", "masoor", "chana", "दाल", "डाळ", "ଡାଲି", "ডাল", "દાળ", "ਦਾਲ", "பருப்பு", "పప్పు", "ಬೇಳೆ", "പരിപ്പ്"),
    setOf("turmeric", "haldi", "halad", "haladi", "holud", "hardar", "manjal", "pasupu", "arishina", "manjal", "हल्दी", "हळद", "ହଳଦೀ", "হলুদ", "હળદર", "ਹਲਦੀ", "மஞ்சள்", "పసుపు", "ಅರಿಶಿನ", "മഞ്ഞൾ"),
    setOf("tea", "chai", "chaa", "chaha", "cha", "tea", "teaneer", "chaya", "चाय", "चहा", "ଚା", "চা", "ચા", "ਚਾਹ", "தேநீர்", "టీ", "ಚಹಾ", "ചായ"),
    setOf("soap", "sabun", "saban", "soppu", "sabbu", "साबुन", "साबण", "ସାବୁନ", "সাবান", "સાબુ", "ਸਾਬਣ", "சோப்பு", "సబ్బు", "ಸಾಬೂನು", "സോപ്പ്"),
    setOf("ghee", "tup", "tupa", "ghia", "nei", "neyyi", "tuppa", "ney", "घी", "तूप", "ଘିଅ", "ঘি", "ઘી", "ਘਿਓ", "நெய்", "నెయ్యಿ", "ತುಪ್ಪ", "നെയ്യ്"),
    setOf("jaggery", "gud", "gul", "guda", "vellam", "bellam", "bella", "sharkkara", "गुड़", "गूळ", "ଗୁଡ଼", "গুড়", "ગોળ", "ਗੁੜ", "வெல்லம்", "బెల్లం", "ಬೆಲ್ಲ", "ശർക്കര"),
    setOf("chilli", "mirch", "mirchi", "lanka", "lonka", "marchu", "milagai", "mirapa", "menasinakai", "mulaku", "मिर्च", "मिरची", "ଲଙ୍କା", "লঙ্কা", "મરચું", "ਮਿਰਚ", "மிளகாய்", "మిర్చి", "ಮೆಣಸಿನಕಾಯಿ", "മുളക്"),
  )

  private val devanagariMap = mapOf(
    'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
    'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
    'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'च' to "ch", 'छ' to "chh",
    'ज' to "j", 'झ' to "jh", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh",
    'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
    'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
    'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh",
    'स' to "s", 'ह' to "h", 'ळ' to "l",
    'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
    'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ं' to "n", 'ँ' to "n",
  )

  private val bengaliMap = mapOf(
    'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u",
    'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou",
    'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'চ' to "ch", 'ছ' to "chh",
    'জ' to "j", 'ঝ' to "jh", 'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh",
    'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
    'প' to "p", 'ফ' to "ph", 'ব' to "b", 'ভ' to "bh", 'ম' to "m",
    'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
    'স' to "s", 'হ' to "h", 'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u",
    'ೂ' to "u", 'ে' to "e", 'ো' to "o", 'ং' to "ng", 'ঁ' to "n",
  )

  private val odiaMap = mapOf(
    'ଅ' to "a", 'ଆ' to "a", 'ଇ' to "i", 'ଈ' to "i", 'ଉ' to "u", 'ଊ' to "u",
    'ଏ' to "e", 'ଓ' to "o", 'କ' to "k", 'ଖ' to "kh", 'ଗ' to "g", 'ଘ' to "gh",
    'ଚ' to "ch", 'ଛ' to "chh", 'ଜ' to "j", 'ଟ' to "t", 'ଡ' to "d", 'ଣ' to "n",
    'ତ' to "t", 'ଥ' to "th", 'ଦ' to "d", 'ଧ' to "dh", 'ନ' to "n",
    'ପ' to "p", 'ଫ' to "ph", 'ବ' to "b", 'ଭ' to "bh", 'ମ' to "m",
    'ଯ' to "y", 'ର' to "r", 'ଲ' to "l", 'ଳ' to "l", 'ଶ' to "sh", 'ସ' to "s",
    'ହ' to "h", 'ା' to "a", 'ି' to "i", 'ୀ' to "i", 'ು' to "u", 'ୁ' to "u",
    'େ' to "e", 'ୋ' to "o", 'ଂ' to "n",
  )

  private val gujaratiMap = mapOf(
    'અ' to "a", 'આ' to "a", 'ઇ' to "i", 'ઈ' to "i", 'ઉ' to "u", 'એ' to "e", 'ઓ' to "o",
    'ક' to "k", 'ખ' to "kh", 'ગ' to "g", 'ઘ' to "gh", 'ચ' to "ch", 'જ' to "j",
    'ટ' to "t", 'ડ' to "d", 'ણ' to "n", 'ત' to "t", 'થ' to "th", 'દ' to "d", 'ધ' to "dh",
    'ન' to "n", 'પ' to "p", 'ફ' to "ph", 'બ' to "b", 'ભ' to "bh", 'મ' to "m",
    'ય' to "y", 'ર' to "r", 'લ' to "l", 'વ' to "v", 'શ' to "sh", 'સ' to "s", 'હ' to "h",
    'ા' to "a", 'િ' to "i", 'ી' to "i", 'ુ' to "u", 'ૂ' to "u", 'ે' to "e", 'ો' to "o", 'ં' to "n",
  )

  private val gurmukhiMap = mapOf(
    'ਅ' to "a", 'ਆ' to "a", 'ਇ' to "i", 'ਈ' to "i", 'ਉ' to "u", 'ਏ' to "e", 'ਓ' to "o",
    'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਚ' to "ch", 'ਜ' to "j",
    'ਟ' to "t", 'ਡ' to "d", 'ਤ' to "t", 'ਥ' to "th", 'ਦ' to "d", 'ਧ' to "dh",
    'ਨ' to "n", 'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m",
    'ਯ' to "y", 'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v", 'ਸ' to "s", 'ਹ' to "h",
    'ਾ' to "a", 'ਿ' to "i", 'ੀ' to "i", 'ੁ' to "u", 'ੂ' to "u", 'ੇ' to "e", 'ੋ' to "o", 'ਂ' to "n", 'ੰ' to "n",
  )

  private val tamilMap = mapOf(
    'அ' to "a", 'ஆ' to "a", 'இ' to "i", 'ஈ' to "i", 'உ' to "u", 'எ' to "e", 'ஒ' to "o",
    'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஜ' to "j", 'ஞ' to "ny", 'ட' to "t",
    'ண' to "n", 'த' to "t", 'ந' to "n", 'ப' to "p", 'ம' to "m", 'ய' to "y",
    'ர' to "r", 'ல' to "l", 'வ' to "v", 'ழ' to "zh", 'ள' to "l", 'ற' to "r", 'ன' to "n",
    'ஸ' to "s", 'ஷ' to "sh", 'ஹ' to "h", 'ா' to "a", 'ி' to "i", 'ீ' to "i", 'ு' to "u", 'ூ' to "u",
    'ெ' to "e", 'ே' to "e", 'ொ' to "o", 'ோ' to "o",
  )

  private val teluguMap = mapOf(
    'అ' to "a", 'ఆ' to "a", 'ఇ' to "i", 'ఈ' to "i", 'ఉ' to "u", 'ఎ' to "e", 'ఒ' to "o",
    'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'చ' to "ch", 'జ' to "j",
    'ట' to "t", 'డ' to "d", 'ణ' to "n", 'త' to "t", 'ద' to "d", 'న' to "n",
    'ప' to "p", 'ఫ' to "ph", 'బ' to "b", 'భ' to "bh", 'మ' to "m",
    'య' to "y", 'ర' to "r", 'ల' to "l", 'వ' to "v", 'శ' to "sh", 'స' to "s", 'హ' to "h",
    'ా' to "a", 'ి' to "i", 'ీ' to "i", 'ు' to "u", 'ూ' to "u", 'ె' to "e", 'ే' to "e", 'ొ' to "o", 'ో' to "o", 'ం' to "m",
  )

  private val kannadaMap = mapOf(
    'ಅ' to "a", 'ಆ' to "a", 'ಇ' to "i", 'ಈ' to "i", 'ಉ' to "u", 'ಎ' to "e", 'ಒ' to "o",
    'ಕ' to "k", 'ಖ' to "kh", 'ಗ' to "g", 'ಘ' to "gh", 'ಚ' to "ch", 'ಜ' to "j",
    'ಟ' to "t", 'ಡ' to "d", 'ಣ' to "n", 'ತ' to "t", 'ದ' to "d", 'ನ' to "n",
    'ಪ' to "p", 'ಫ' to "ph", 'ಬ' to "b", 'ಭ' to "bh", 'ಮ' to "m",
    'ಯ' to "y", 'ರ' to "r", 'ಲ' to "l", 'ವ' to "v", 'ಶ' to "sh", 'ಸ' to "s", 'ಹ' to "h",
    'ಾ' to "a", 'ಿ' to "i", 'ೀ' to "i", 'ು' to "u", 'ೂ' to "u", 'ೆ' to "e", 'ೇ' to "e", 'ೊ' to "o", 'ೋ' to "o", 'ಂ' to "m",
  )

  private val malayalamMap = mapOf(
    'അ' to "a", 'ആ' to "a", 'ഇ' to "i", 'ഈ' to "i", 'ഉ' to "u", 'എ' to "e", 'ഒ' to "o",
    'ക' to "k", 'ഖ' to "kh", 'ഗ' to "g", 'ഘ' to "gh", 'ച' to "ch", 'ജ' to "j",
    'ട' to "t", 'ഡ' to "d", 'ണ' to "n", 'ത' to "t", 'ദ' to "d", 'ന' to "n",
    'പ' to "p", 'ഫ' to "ph", 'ബ' to "b", 'ഭ' to "bh", 'മ' to "m",
    'യ' to "y", 'ര' to "r", 'ല' to "l", 'വ' to "v", 'ശ' to "sh", 'സ' to "s", 'ഹ' to "h",
    'ാ' to "a", 'ി' to "i", 'ീ' to "i", 'ു' to "u", 'ൂ' to "u", 'െ' to "e", 'േ' to "e", 'ൊ' to "o", 'ോ' to "o", 'ം' to "m",
  )

  private val combinedCharMap: Map<Char, String> =
    devanagariMap + bengaliMap + odiaMap + gujaratiMap + gurmukhiMap + tamilMap + teluguMap + kannadaMap + malayalamMap

  fun transliterateToLatin(input: String): String {
    if (input.isBlank()) return ""
    val sb = StringBuilder(input.length)
    for (ch in input) {
      val mapped = combinedCharMap[ch]
      when {
        mapped != null -> sb.append(mapped)
        ch == '्' || ch == '୍' || ch == '্' || ch == '્' || ch == '੍' || ch == '்' || ch == '్' || ch == '್' || ch == '്' -> Unit
        else -> sb.append(ch.lowercaseChar())
      }
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
  }

  /**
   * Matches [query] against any set of candidate strings (product name, brand, category,
   * regional translations, SKU, barcode) supporting:
   * 1. Direct case-insensitive substring match
   * 2. Indic-script to Latin transliterated match (e.g. "चावल" matches "Chawal", "ଆଟା" matches "Atta")
   * 3. Cross-language commodity synonym matching (e.g. searching "Chawal" or "ଅଟା" finds "Rice" / "Atta")
   */
  fun matchesRegionalQuery(query: String, vararg candidates: String): Boolean {
    val cleanQuery = query.trim()
    if (cleanQuery.isEmpty()) return true
    val latinQuery = transliterateToLatin(cleanQuery)
    val queryTokens = (cleanQuery.lowercase().split(Regex("[\\s,/-]+")) + latinQuery.split(Regex("[\\s,/-]+")))
      .filter { it.isNotBlank() }
      .toSet()

    val expandedSynonyms = expandSynonyms(queryTokens + cleanQuery.lowercase() + latinQuery)

    for (candidate in candidates) {
      if (candidate.isBlank()) continue
      if (candidate.contains(cleanQuery, ignoreCase = true)) return true
      val latinCandidate = transliterateToLatin(candidate)
      if (latinQuery.isNotBlank() && latinCandidate.contains(latinQuery, ignoreCase = true)) return true

      val candTokens = (candidate.lowercase().split(Regex("[\\s,/-]+")) + latinCandidate.split(Regex("[\\s,/-]+")))
        .filter { it.isNotBlank() }
      for (syn in expandedSynonyms) {
        if (candTokens.any { it.contains(syn) || syn.contains(it) && it.length >= 3 }) {
          return true
        }
      }
    }
    return false
  }

  fun expandSynonyms(tokens: Set<String>): Set<String> {
    val out = tokens.toMutableSet()
    for (group in commodityGroups) {
      if (tokens.any { t -> group.any { g -> g.equals(t, ignoreCase = true) || (t.length >= 3 && g.contains(t, ignoreCase = true)) } }) {
        out.addAll(group.map { it.lowercase() })
      }
    }
    return out
  }
}
