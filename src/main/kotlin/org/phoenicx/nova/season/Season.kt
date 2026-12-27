package org.phoenicx.nova.season

import androidx.compose.runtime.mutableStateOf
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.i18n.I18n
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * A festival PHOENIXA dresses up for. [id] names its scene in assets/seasons.json; [title] and [greeting] are translated.
 * [local] and [native]: the same in the language of the place it belongs to.
 */
enum class Fest(val id: String, val title: String, val greeting: String, private val local: String? = null, private val native: String? = null) {
    NewYear("newyear", "New Year", "Happy New Year"),
    Republic("republic", "Republic Day", "Happy Republic Day"),
    Valentine("valentine", "Valentine's Day", "Happy Valentine's Day"),
    EidFitr("eid", "Eid al-Fitr", "Eid Mubarak"),
    Easter("easter", "Easter", "Happy Easter"),
    Vishu("vishu", "Vishu", "Happy Vishu", "വിഷു", "വിഷു ആശംസകൾ"),
    Pooram("pooram", "Thrissur Pooram", "Happy Pooram", "തൃശ്ശൂർ പൂരം", "പൂരം ആശംസകൾ"),
    EidAdha("eid", "Eid al-Adha", "Eid Mubarak"),
    Monsoon("monsoon", "Monsoon", "The rains are here", "മഴക്കാലം", "മഴക്കാലം വന്നു"),
    Independence("independence", "Independence Day", "Happy Independence Day"),
    Onam("onam", "Onam", "Happy Onam", "ഓണം", "ഓണാശംസകൾ"),
    Diwali("diwali", "Diwali", "Happy Diwali"),
    Halloween("halloween", "Halloween", "Happy Halloween"),
    Piravi("piravi", "Kerala Piravi", "Happy Kerala Piravi", "കേരളപ്പിറവി", "കേരളപ്പിറവി ആശംസകൾ"),
    Christmas("christmas", "Christmas", "Merry Christmas"),

    // India
    Pongal("pongal", "Pongal & Makar Sankranti", "Happy Pongal", "पोंगल · मकर संक्रांति", "मकर संक्रांति की शुभकामनाएँ"),
    Holi("holi", "Holi", "Happy Holi", "होली", "होली की शुभकामनाएँ"),
    Rakhi("rakhi", "Raksha Bandhan", "Happy Raksha Bandhan", "रक्षाबंधन", "रक्षाबंधन की शुभकामनाएँ"),
    Ganesh("ganesh", "Ganesh Chaturthi", "Happy Ganesh Chaturthi", "गणेश चतुर्थी", "गणेश चतुर्थी की शुभकामनाएँ"),
    Navaratri("navaratri", "Navaratri & Dussehra", "Happy Navaratri", "नवरात्रि · दशहरा", "शुभ नवरात्रि"),

    // Germany
    Karneval("carnival", "Carnival", "Happy Carnival", "Karneval · Fasching", "Helau & Alaaf!"),
    Oktoberfest("oktoberfest", "Oktoberfest", "Happy Oktoberfest", "Oktoberfest", "O’zapft is!"),
    UnityDe("unityde", "German Unity Day", "Happy Unity Day", "Tag der Deutschen Einheit", "Schönen Tag der Deutschen Einheit"),
    Martin("martin", "St. Martin's Day", "Happy St. Martin's Day", "Sankt Martin", "Schönen Martinstag"),
    Nikolaus("nikolaus", "St. Nicholas Day", "Happy St. Nicholas Day", "Nikolaus", "Schönen Nikolaustag"),
    Advent("advent", "Advent", "Happy Advent", "Advent", "Schöne Adventszeit"),

    // France
    Epiphanie("epiphany", "Epiphany", "Happy Epiphany", "Épiphanie", "Bonne Épiphanie"),
    Musique("musique", "World Music Day", "Happy Music Day", "Fête de la Musique", "Bonne Fête de la Musique"),
    Bastille("bastille", "Bastille Day", "Happy Bastille Day", "Fête nationale", "Bon 14 Juillet"),

    // UK
    Patrick("patrick", "St. Patrick's Day", "Happy St. Patrick's Day"),
    Bonfire("bonfire", "Bonfire Night", "Happy Bonfire Night"),

    // USA
    July4("july4", "Fourth of July", "Happy Fourth of July"),
    Thanksgiving("thanksgiving", "Thanksgiving", "Happy Thanksgiving"),

    // Gulf
    Ramadan("ramadan", "Ramadan", "Ramadan Kareem", "رمضان", "رمضان كريم"),
    Saudi("saudi", "Saudi National Day", "Happy Saudi National Day", "اليوم الوطني السعودي", "يوم وطني سعيد"),
    Uae("uae", "UAE National Day", "Happy UAE National Day", "عيد الاتحاد الإماراتي", "عيد اتحاد سعيد"),

    // Italy
    Carnevale("carnival", "Carnival", "Happy Carnival", "Carnevale", "Buon Carnevale"),
    Repubblica("italy", "Italian Republic Day", "Happy Republic Day", "Festa della Repubblica", "Buona Festa della Repubblica"),

    // Spain
    Reyes("epiphany", "Three Kings' Day", "Happy Three Kings' Day", "Día de Reyes", "Felices Reyes"),
    SanJuan("sanjuan", "Night of San Juan", "Happy San Juan", "Noche de San Juan", "Feliz Noche de San Juan"),

    // China
    Lunar("lunar", "Lunar New Year", "Happy Lunar New Year", "春节", "新春快乐"),
    MidAutumn("midautumn", "Mid-Autumn Festival", "Happy Mid-Autumn Festival", "中秋节", "中秋快乐"),

    // Japan
    Sakura("sakura", "Cherry blossom season", "Cherry blossom season", "お花見", "桜の季節"),
    Tanabata("tanabata", "Tanabata", "Happy Tanabata", "七夕", "七夕まつり"),

    // Brazil
    Carnaval("carnival", "Carnival", "Happy Carnival", "Carnaval", "Feliz Carnaval"),
    Junina("junina", "Festa Junina", "Happy Festa Junina", "Festa Junina", "Viva São João!"),
    Brazil("brazil", "Brazil's Independence Day", "Happy Independence Day", "Independência do Brasil", "Feliz Dia da Independência"),

    // Portugal
    Entrudo("carnival", "Carnival", "Happy Carnival", "Carnaval", "Bom Carnaval"),
    Liberdade("carnation", "Freedom Day (25 April)", "Happy Freedom Day", "Dia da Liberdade", "Viva a Liberdade!"),
    PortugalDay("portugal", "Portugal Day", "Happy Portugal Day", "Dia de Portugal", "Feliz Dia de Portugal"),
    Santos("santos", "Popular Saints", "Happy Popular Saints", "Santos Populares", "Bons Santos Populares"),
    ;

    /** A region's own festivals speak its language; the worldwide ones that of the app */
    private fun langIn(r: Region) = r.lang?.takeIf { this in r.own } ?: I18n.code
    fun localIn(r: Region): String = local ?: I18n.text(langIn(r), title)
    fun greetingIn(r: Region): String = native ?: I18n.text(langIn(r), greeting)
}

/** Which festivals someone sees. Every region also has the worldwide ones; its own come first when two meet. */
enum class Region(val key: String, val title: String, /** null: the language of the app */ val lang: String?, val own: List<Fest>) {
    Off("", "Off", null, emptyList()),
    International("international", "International", null, emptyList()),
    Kerala("kerala", "Kerala", "ml", listOf(
        Fest.Vishu, Fest.Pooram, Fest.Monsoon, Fest.Onam, Fest.Piravi, Fest.Republic, Fest.Independence, Fest.Diwali,
    )),
    India("india", "India", "hi", listOf(Fest.Pongal, Fest.Republic, Fest.Holi, Fest.Rakhi, Fest.Independence, Fest.Ganesh, Fest.Navaratri, Fest.Diwali)),
    Germany("germany", "Germany", "de", listOf(Fest.Karneval, Fest.UnityDe, Fest.Oktoberfest, Fest.Martin, Fest.Nikolaus, Fest.Advent)),
    France("france", "France", "fr", listOf(Fest.Epiphanie, Fest.Musique, Fest.Bastille)),
    Britain("britain", "UK & Ireland", "en", listOf(Fest.Patrick, Fest.Bonfire)),
    Usa("usa", "USA", "en", listOf(Fest.July4, Fest.Thanksgiving)),
    Gulf("gulf", "Gulf countries", "ar", listOf(Fest.Ramadan, Fest.Saudi, Fest.Uae)),
    Italy("italy", "Italy", "it", listOf(Fest.Carnevale, Fest.Repubblica)),
    Spain("spain", "Spain", "es", listOf(Fest.Reyes, Fest.SanJuan)),
    China("china", "China & East Asia", "zh", listOf(Fest.Lunar, Fest.MidAutumn)),
    Japan("japan", "Japan", "ja", listOf(Fest.Sakura, Fest.Tanabata)),
    Brazil("brazil", "Brazil", "pt", listOf(Fest.Carnaval, Fest.Junina, Fest.Brazil)),
    Portugal("portugal", "Portugal", "pt", listOf(Fest.Entrudo, Fest.Liberdade, Fest.PortugalDay, Fest.Santos));

    val fests: List<Fest> get() = if (this == Off) emptyList() else own + WORLD

    companion object {
        val WORLD = listOf(Fest.NewYear, Fest.Valentine, Fest.EidFitr, Fest.Easter, Fest.EidAdha, Fest.Halloween, Fest.Christmas)
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Off

        /** The region of a country ("DE" → Germany); Kerala for those in India who use Malayalam */
        fun ofCountry(c: String, malayalam: Boolean): Region = when (c.uppercase()) {
            "IN" -> if (malayalam) Kerala else India
            "DE", "AT", "CH", "LI" -> Germany
            "FR", "MC" -> France
            "GB", "IE", "IM", "JE", "GG" -> Britain
            "US" -> Usa
            "SA", "AE", "QA", "KW", "BH", "OM" -> Gulf
            "IT", "SM", "VA" -> Italy
            "ES" -> Spain
            "CN", "HK", "MO", "TW" -> China
            "JP" -> Japan
            "BR" -> Brazil
            "PT" -> Portugal
            else -> International
        }
    }
}

object Season {
    /** Days are counted from 1970, without a time of day */
    private fun day(y: Int, m: Int, d: Int): Int =
        (GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, m - 1, d) }.timeInMillis / 86_400_000L).toInt()

    private fun today(): Int = Calendar.getInstance().let { day(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    private fun year(): Int = Calendar.getInstance().get(Calendar.YEAR)

    /**
     * Main days of the festivals that move, as month * 100 + day, from 2026 to 2032. (Those that follow the moon
     * can differ by a day from place to place; the days around them are included below.)
     */
    private const val FIRST = 2026
    private val moving = mapOf(
        Fest.EidFitr to intArrayOf(321, 310, 227, 215, 205, 125, 115),
        Fest.Easter to intArrayOf(405, 328, 416, 401, 421, 413, 328),
        Fest.Vishu to intArrayOf(415, 415, 414, 414, 415, 415, 414),
        Fest.Pooram to intArrayOf(426, 417, 504, 424, 512, 502, 421),
        Fest.EidAdha to intArrayOf(528, 517, 506, 425, 414, 403, 322),
        Fest.Onam to intArrayOf(826, 912, 901, 822, 909, 830, 916),
        Fest.Diwali to intArrayOf(1108, 1029, 1017, 1105, 1026, 1114, 1102),
        Fest.Holi to intArrayOf(304, 322, 311, 301, 320, 309, 327),
        Fest.Rakhi to intArrayOf(828, 817, 805, 823, 813, 802, 820),
        Fest.Ganesh to intArrayOf(914, 904, 823, 911, 901, 920, 908),
        Fest.Navaratri to intArrayOf(1020, 1009, 927, 1016, 1006, 1025, 1014), // (Dussehra, its last day)
        Fest.Lunar to intArrayOf(217, 206, 126, 213, 203, 123, 211),
        Fest.MidAutumn to intArrayOf(925, 915, 1003, 922, 912, 1001, 919),
    )

    /** First and last day of [f] in the year [y] (New Year starts in the December before) */
    private fun span(f: Fest, y: Int): IntRange? {
        fun main(of: Fest): Int? = moving[of]?.getOrNull(y - FIRST)?.let { day(y, it / 100, it % 100) }
        fun near(before: Int, after: Int, of: Fest = f): IntRange? = main(of)?.let { it - before..it + after }
        /** 0 Sunday … 6 Saturday (1 Jan 1970 was a Thursday) */
        fun weekday(d: Int) = (d + 4) % 7
        return when (f) {
            Fest.NewYear -> day(y - 1, 12, 30)..day(y, 1, 2)
            Fest.Republic -> day(y, 1, 25)..day(y, 1, 26)
            Fest.Valentine -> day(y, 2, 13)..day(y, 2, 14)
            Fest.EidFitr -> near(1, 2)
            Fest.Easter -> near(1, 1)
            Fest.Vishu -> near(2, 1)
            Fest.Pooram -> near(1, 1)
            Fest.EidAdha -> near(1, 2)
            Fest.Monsoon -> day(y, 6, 1)..day(y, 6, 7)
            Fest.Independence -> day(y, 8, 14)..day(y, 8, 15)
            Fest.Onam -> near(9, 2) // Atham to the fourth Onam
            Fest.Diwali -> near(2, 1)
            Fest.Halloween -> day(y, 10, 29)..day(y, 10, 31)
            Fest.Piravi -> day(y, 11, 1)..day(y, 11, 2)
            Fest.Christmas -> day(y, 12, 15)..day(y, 12, 26)
            Fest.Pongal -> day(y, 1, 13)..day(y, 1, 16)
            Fest.Holi, Fest.Rakhi -> near(1, 1)
            Fest.Ganesh -> near(1, 2)
            Fest.Navaratri -> near(9, 1)
            Fest.Karneval, Fest.Carnevale, Fest.Carnaval, Fest.Entrudo -> main(Fest.Easter)?.let { it - 52..it - 47 } // Thursday to Shrove Tuesday
            Fest.Oktoberfest -> { // The Saturday after 15 September, to the first Sunday of October (or the 3rd, if later)
                val a = (day(y, 9, 16)..day(y, 9, 22)).first { weekday(it) == 6 }
                a..maxOf(day(y, 10, 3), (day(y, 10, 1)..day(y, 10, 7)).first { weekday(it) == 0 })
            }
            Fest.UnityDe -> day(y, 10, 3)..day(y, 10, 3)
            Fest.Martin -> day(y, 11, 10)..day(y, 11, 11)
            Fest.Nikolaus -> day(y, 12, 5)..day(y, 12, 6)
            Fest.Advent -> (day(y, 11, 27)..day(y, 12, 3)).first { weekday(it) == 0 }..day(y, 12, 23)
            Fest.Epiphanie, Fest.Reyes -> day(y, 1, 5)..day(y, 1, 6)
            Fest.Musique -> day(y, 6, 20)..day(y, 6, 21)
            Fest.Bastille -> day(y, 7, 13)..day(y, 7, 14)
            Fest.Patrick -> day(y, 3, 16)..day(y, 3, 17)
            Fest.Bonfire -> day(y, 11, 4)..day(y, 11, 5)
            Fest.July4 -> day(y, 7, 3)..day(y, 7, 4)
            Fest.Thanksgiving -> (day(y, 11, 22)..day(y, 11, 28)).first { weekday(it) == 4 }.let { it - 3..it + 1 }
            Fest.Ramadan -> main(Fest.EidFitr)?.let { it - 30..it - 2 }
            Fest.Saudi -> day(y, 9, 22)..day(y, 9, 23)
            Fest.Uae -> day(y, 12, 1)..day(y, 12, 3)
            Fest.Repubblica -> day(y, 6, 1)..day(y, 6, 2)
            Fest.SanJuan -> day(y, 6, 23)..day(y, 6, 24)
            Fest.Lunar -> near(1, 5)
            Fest.MidAutumn -> near(1, 1)
            Fest.Sakura -> day(y, 3, 25)..day(y, 4, 5)
            Fest.Tanabata -> day(y, 7, 6)..day(y, 7, 7)
            Fest.Junina -> day(y, 6, 12)..day(y, 6, 29)
            Fest.Brazil -> day(y, 9, 6)..day(y, 9, 7)
            Fest.Liberdade -> day(y, 4, 24)..day(y, 4, 25)
            Fest.PortugalDay -> day(y, 6, 9)..day(y, 6, 10)
            Fest.Santos -> day(y, 6, 12)..day(y, 6, 24)
        }
    }

    /** Now, or the next time [f] comes */
    fun next(f: Fest): IntRange? {
        val now = today()
        return (year()..year() + 2).firstNotNullOfOrNull { y -> span(f, y)?.takeIf { it.last >= now } }
    }

    fun isNow(f: Fest) = next(f)?.contains(today()) == true

    /** The festival of today for [r], if there is one */
    fun now(r: Region): Fest? = r.fests.firstOrNull { isNow(it) }

    /** Onam: which of the ten days from Atham it is */
    fun dayOf(f: Fest): Int = next(f)?.takeIf { f == Fest.Onam && today() in it }?.let { (today() - it.first + 1).coerceIn(1, 10) } ?: 10

    /** The scene in assets/seasons.json: [Fest.id], and for Advent with as many candles as Sundays have passed */
    fun scene(f: Fest): String = if (f != Fest.Advent) f.id else
        f.id + (next(f)?.takeIf { today() in it }?.let { (today() - it.first) / 7 + 1 }?.coerceIn(1, 4) ?: 4)

    /** "30 Dec – 2 Jan 2027" */
    fun dates(f: Fest): String {
        val s = next(f) ?: return ""
        fun show(d: Int, year: Boolean): String {
            val f = java.time.format.DateTimeFormatter.ofLocalizedPattern(if (year) "yMMMd" else "MMMd").withLocale(I18n.locale)
            return java.time.LocalDate.ofEpochDay(d.toLong()).format(f)
        }
        val otherYear = s.last >= day(year() + 1, 1, 1)
        return if (s.first == s.last) show(s.last, otherYear) else "${show(s.first, false)} – ${show(s.last, otherYear)}"
    }

    // ---- Whose festivals ----

    private const val AUTO = "auto"
    private val choice = mutableStateOf(NovaApp.instance.prefs.seasonRegion)

    /** True until someone chooses a region (or Off) in Settings → Seasonal themes; that choice then stays */
    val auto: Boolean get() = choice.value == AUTO

    /** In use: the chosen one, or the one of the country this device is in */
    val region: Region get() = if (auto) here else Region.of(choice.value)

    fun choose(r: Region?) { val k = r?.key ?: AUTO; choice.value = k; NovaApp.instance.prefs.seasonRegion = k }

    private class Place(val country: String, val keralaSim: Boolean, val hasNetwork: Boolean)
    private val place = mutableStateOf(look())
    /** Person → region that their phone found, kept in their account on the server (for TVs, which have no SIM) */
    private val fromPhone = mutableStateOf<Pair<String, String>?>(null)

    /** Where this PC is: the country in Windows' settings (Time & language → Region). Nothing is sent anywhere for it. */
    private fun look(): Place = Place(org.phoenicx.nova.platform.WindowsRegion.country, keralaSim = false, hasNetwork = false)

    fun lookAgain() { place.value = look() }

    /** The region of this place */
    val here: Region get() {
        val p = place.value
        val prefs = NovaApp.instance.prefs
        val kerala = p.keralaSim || I18n.code == "ml" || "ml" in I18n.deviceLanguages ||
            org.phoenicx.nova.data.Lang.name(prefs.audioLang) == "Malayalam" ||
            // (A phone on another state's network knows better than what was kept before)
            !p.hasNetwork && fromPhone.value?.let { it.first == prefs.activeKey && it.second == Region.Kerala.key } == true
        return Region.ofCountry(p.country, kerala)
    }

    /** A phone in Kerala tells the person's account, and a TV in India asks it */
    suspend fun share() {
        val p = place.value
        val prefs = NovaApp.instance.prefs
        val who = prefs.activeKey ?: return
        if (!p.country.equals("IN", true)) return
        val api = NovaApp.instance.api
        if (p.hasNetwork) {
            val mine = here.key
            if (prefs.sharedRegion == "$who $mine") return
            runCatching { api.setSharedRegion(mine) }.onSuccess { prefs.sharedRegion = "$who $mine" }
        } else {
            prefs.sharedRegion?.takeIf { it.startsWith("$who ") }?.let { fromPhone.value = who to it.substringAfterLast(' ') }
            runCatching { api.sharedRegion() }.onSuccess { r ->
                if (prefs.activeKey == who) { fromPhone.value = who to r.orEmpty(); prefs.sharedRegion = "$who ${r.orEmpty()}" }
            }
        }
    }

    /** The banner picture last seen on Home, to show previews on something familiar */
    var picture: String? = null

    // ---- Trying one on Home for 20 seconds ----

    class Trial(val fest: Fest, val endsAt: Long)
    const val TRIAL_MS = 20_000L
    val trial = mutableStateOf<Trial?>(null)

    fun startTrial(f: Fest, nav: Navigator) {
        trial.value = Trial(f, (System.nanoTime() / 1_000_000) + TRIAL_MS)
        nav.tab(Screen.Home)
        nav.focusNavOnEnter = false
    }

    /** Everything as it was; back on the festival list if you stayed on Home */
    fun endTrial(nav: Navigator) {
        if (trial.value == null) return
        trial.value = null
        if (nav.stack.size == 1 && nav.current == Screen.Home) { nav.push(Screen.Settings); nav.push(Screen.Seasons) }
    }

    /** What Home wears at this moment */
    fun showing(): Fest? = trial.value?.fest ?: now(region)
}
