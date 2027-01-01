package dev.omakey.core.predict

import dev.omakey.core.predict.lm.LanguageModel

/**
 * Words the keyboard never brings up by itself. The models are built from web text, so "big" was
 * followed by three body parts and "Hardc" offered a row of porn searches (developer report,
 * 2026-12-30).
 *
 * This is about what is *offered*, never about what may be typed: every one of these words can be
 * typed, is left alone by autocorrect, and stays a known word.
 *
 * - [hidden] words (porn, slurs) are not guessed, completed or corrected to. Typed in full they
 *   are shown like any word, and one the user uses or saved is completed again.
 * - [quiet] words (swearing, anatomy) are not guessed as the next word, nor offered in place of a
 *   real word ("duck", "shut"). "fuc" still completes, and "fucj" is still fixed.
 * - [associated] words are ordinary ("gay", "girls", "black") and are guessed as usual, except in a
 *   row that is porn already, where they are there for the same reason.
 *
 * An entry ending in `*` covers every word starting with it; the rest are whole words.
 */
class ExplicitWords private constructor(hidden: List<String>, quiet: List<String>) {
    private val hiddenWords = hidden.filterNot { it.endsWith('*') }.toHashSet()
    private val hiddenStems = hidden.filter { it.endsWith('*') }.map { it.dropLast(1) }
    private val quietWords = quiet.filterNot { it.endsWith('*') }.toHashSet()
    private val quietStems = quiet.filter { it.endsWith('*') }.map { it.dropLast(1) }

    /** [word] in lookup form; either word of a split or of a hyphenated word counts. */
    fun isHidden(word: String): Boolean =
        if (isSeveral(word)) word.split(' ', '-').any(::isHidden) else word in hiddenWords || hiddenStems.any(word::startsWith)

    fun isNeverGuessed(word: String): Boolean =
        if (isSeveral(word)) word.split(' ', '-').any(::isNeverGuessed) else isHidden(word) || word in quietWords || quietStems.any(word::startsWith)

    private fun isSeveral(word: String) = ' ' in word || '-' in word

    /** Whether the likeliest words after [previousId] show the model learned it from porn. */
    fun isExplicitContext(model: LanguageModel, previousId: Int): Boolean =
        previousId != LanguageModel.NO_WORD &&
            model.bigramRow(previousId).take(CONTEXT_ROW).count { isHidden(model.wordAt(model.bigramWordId(it))) } >= CONTEXT_HITS

    fun isAssociated(word: String): Boolean = word in ASSOCIATED

    companion object {
        private const val CONTEXT_ROW = 12
        private const val CONTEXT_HITS = 2

        /** For [localeId] ("en_US"); a language without a list still gets the international words. */
        fun of(localeId: String): ExplicitWords = lists.getOrPut(localeId.substringBefore('_')) {
            val language = localeId.substringBefore('_')
            ExplicitWords(
                INTERNATIONAL + words(HIDDEN[language]),
                words(QUIET[language]),
            )
        }

        private val lists = java.util.concurrent.ConcurrentHashMap<String, ExplicitWords>()

        private fun words(list: String?): List<String> = list?.trim()?.split(Regex("\\s+")).orEmpty()

        private val INTERNATIONAL = words(
            """
            porn porno pornos porns pornstar* pornhub* pornograph* pornográf* xxx hentai milf milfs blowjob* gangbang*
            bukkake dildo dildos creampie* cumshot* handjob* deepthroat* bdsm camgirl* xvideos xhamster redtube youporn
            """,
        )

        private val HIDDEN = mapOf(
            "en" to """
                sex sexy sexe sexo sexcam* anal cock cocks cocksuck* pussy pussies tits titties titty boob boobs boobies cum
                cums cumming dick dicks dickhead* slut sluts slutty whore whores horny threesome* orgy orgies masturbat* erotic
                erotica fetish* topless upskirt* busty clit clits shemale* tranny trannies nigger* nigga niggas faggot* fag
                fags fisting rimjob* footjob* kinky zoophilia cunt cunts jizz pornographic twink twinks
            """,
            "de" to """
                sex sexy ficken fickt fick ficke gefickt fotze* muschi muschis titten nutte nutten wichsen wichser wichse
                sperma bumsen möse arschfick* anal erotik erotisch* neger
            """,
            "es" to """
                sexo sexy follar follando folla follada polla pollas putita tetas verga vergas mamada mamadas anal masturb*
                chocho
            """,
            "fr" to """
                sexe sexy baisée nichons nichon sodomie branler branlette* anal suceuse* partouze* nègre* masturb* salope
                salopes
            """,
            "it" to """
                sesso sexy figa fighe fica tette tetta pompino pompini sborra* sborrat* inculare inculat* anale masturb* frocio
                froci
            """,
            "pl" to """
                seks sex sexy sexi seksu cipa cipy cipka cipki cipkę kutas kutasa kutasy ruchać ruchanie ruchania cycki cycków
                cycate anal analny analne sperma spermy
            """,
            "pt" to """
                sexo sexy buceta* bucetas putaria putinha* peitão cuzinho* gozada* boquete* punheta* anal putona tesão masturb*
            """,
            "ru" to """
                секс секса сексом сексе порно порнуха* порнух* трахать трахает трахал трахнул трахаться сиськи сиски сисек
                минет минета анал анальн* сперма спермы мастурб*
            """,
            "tr" to """
                seks sex sexy porno pornosu sikiş* sikis* amcık amcik yarak yarrak yarrağ* ereksiyon sakso anal mastürb*
            """,
            "uk" to """
                секс сексу сексом порно порнуха* цицьки цицьок мінет мінету анал анальн* сперма сперми мастурб* трахати трахає
            """,
            "ne" to """
                सेक्स यौनसम्पर्क चिक्ने चिक्न चिक्यो चिकेको पुती लाडो रन्डी रण्डी पोर्न पोर्नो
            """,
        )

        private val QUIET = mapOf(
            "en" to """
                fuck fucks fucked fucker fuckers fucking fuckin fuckup motherfuck* shit shits shitty shitting bullshit bitch
                bitches bitching bitchy ass asses asshole assholes arse arsehole bastard bastards piss pissed pissing crap damn
                goddamn wtf stfu prick twat wank* bollocks penis penises vagina vaginas vaginal nipple nipples breasts nude
                nudes nudity naked sexual sexually lingerie escort escorts rape raped rapes raping rapist rapists stripper
                strippers prostitute prostitutes prostitution panties thong thongs erection* penetration retard retards
                retarded fingering incest bestiality orgasm* orgasmic ejaculat* hooker hookers bondage lolita voyeur* booty
                teen teens
            """,
            "de" to """
                scheiße scheiss scheiß scheiss* arsch arschloch arschlöcher nackt nackte nackten penis vagina vergewaltig* mist
                verdammt schwanz schwänze geil geile geiler geilen geiles hure huren
            """,
            "es" to """
                mierda joder jodido cabrón cabrones gilipollas coger pendejo pendejos violar violación vagina tetona coño coños
                puta putas zorra zorras semen culo culos desnud* pene penes orgasmo* maricón maricones erótic* erotic*
            """,
            "fr" to """
                merde putain connard connards connasse con cons conne cul culs nue nues nu nus viol viols violer pénis vagin
                baiser baise bite bites chatte chattes enculer enculé* encule pute putes sperme érotiq* erotiq* éjacul* pédé
                pédés
            """,
            "it" to """
                merda stronzo stronzi stronza coglione coglioni vaffanculo nuda nude nudi stupro pene vagina cazzo cazzi troia
                troie puttana puttane scopare scopata* culo culi erotic* orgasm* negro negri
            """,
            "pl" to """
                gówno cholera nago naga nagie penis pochwa gwałt gwałtu chuj chuja chuje dupa dupy dupę dziwka dziwki dziwkę
                kurwa kurwy jebać jebany jebana erotyczn* erotyk* orgazm* pedał pedały
            """,
            "pt" to """
                merda porra nua nuas nu nus estupro pênis vagina pica foder fodendo fodeu foda pau caralho puta putas peitos cu
                bunda bundas gozar gozando pelada peladas pelado safada safadas viado viados erótic* erotic* orgasmo*
            """,
            "ru" to """
                говно жопа жопу жопе дерьмо изнасил* пенис вагина голый ебать ебал ебет ебёт ебут ебля ебаный хуй хуя хуи хуем
                хуйня пизда пизду пизде пиздец блядь блять бляди шлюха шлюхи шлюху шлюх член члена эрот* оргазм* сосать сука
                суки пидор* проститутк* интим интима голая голые голых
            """,
            "tr" to """
                çıplak ciplak bok lan penis vajina tecavüz* am götü orospu* fahişe* meme memeleri memeler erotik boşalma
                boşalmak azgın azgin orgazm* ibne ibneler
            """,
            "uk" to """
                гівно лайно жопа дупа гола голий голі зґвалт* пеніс єбати єбать їбати хуй хуя хуйня пизда пизди пізда блядь
                бляді шлюха шлюхи повія повії ерот* еротик* оргазм* сука суки підар*
            """,
            "ne" to """
                नाङ्गो नांगो बलात्कार वेश्या अश्लील मुजी मुजीहरू
            """,
        )

        /** Lowercase, as the model writes them. */
        private val ASSOCIATED = words(
            """
            gay gays lesbian lesbians bisexual transgender trans teenage girl girls boys mom moms mature amateur amateurs
            asian asians black ebony latina latinas babe babes wife wives interracial webcam cam cams chat dating hot hardcore pics tgp
            nackte frauen femme femmes mujeres mujer chicas donne ragazze mulheres novinha девушки kadın
            """,
        ).toHashSet()
    }
}
