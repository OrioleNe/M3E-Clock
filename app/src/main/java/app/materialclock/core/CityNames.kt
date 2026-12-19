package app.materialclock.core

import android.icu.text.TimeZoneNames
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Tên thành phố và quốc gia cho các múi giờ IANA.
 *
 * Bảng dựng sẵn tên Việt hóa; tên quốc gia ở các ngôn ngữ khác dùng dữ liệu locale của Android.
 * Dòng có dạng `Múi_giờ=Tên|MãQuốcGia`; dấu `~` giữ tên gốc (Paris, Berlin, Tokyo…).
 */
object CityNames {

    private val localizedZoneNames = ConcurrentHashMap<Locale, TimeZoneNames>()
    private val knownCityNames = ConcurrentHashMap<String, Set<String>>()
    private val supportedLocales = listOf(
        "en", "vi", "es", "pt-BR", "fr", "id", "zh-CN", "hi", "ar", "ru", "ja", "ko",
        "de", "it", "nl", "tr", "el", "ro", "sv", "ta", "fil", "am", "fa", "ur", "bn",
    ).map(Locale::forLanguageTag)

    private val countries: Map<String, String> = COUNTRIES.split(';').associate {
        val (k, v) = it.split('=', limit = 2); k to v
    }

    private data class ZoneName(val vietnameseCity: String, val countryCode: String)

    private val zones: Map<String, ZoneName> = ZONES.lineSequence()
        .filter { it.isNotBlank() }
        .associate { line ->
            val (id, rest) = line.split('=', limit = 2)
            val name = rest.substringBeforeLast('|')
            val cc = rest.substringAfterLast('|')
            id to ZoneName(if (name == "~") englishName(id) else name, cc)
        }

    /** Tên gốc tiếng Anh: `America/New_York` → "New York". */
    fun englishName(id: String): String = id.substringAfterLast('/').replace('_', ' ')

    private fun continent(id: String, locale: Locale): String = when (id.substringBefore('/')) {
        "Africa" -> if (locale.language == "vi") "Châu Phi" else "Africa"
        "America" -> if (locale.language == "vi") "Châu Mỹ" else "America"
        "Antarctica" -> if (locale.language == "vi") "Nam Cực" else "Antarctica"
        "Arctic" -> if (locale.language == "vi") "Bắc Cực" else "Arctic"
        "Asia" -> if (locale.language == "vi") "Châu Á" else "Asia"
        "Atlantic" -> if (locale.language == "vi") "Đại Tây Dương" else "Atlantic"
        "Australia" -> if (locale.language == "vi") "Úc" else "Australia"
        "Europe" -> if (locale.language == "vi") "Châu Âu" else "Europe"
        "Indian" -> if (locale.language == "vi") "Ấn Độ Dương" else "Indian Ocean"
        "Pacific" -> if (locale.language == "vi") "Thái Bình Dương" else "Pacific"
        else -> id.substringBefore('/').replace('_', ' ')
    }

    /** Returns the city and country names appropriate for the device locale. */
    fun lookup(id: String, locale: Locale = Locale.getDefault()): Pair<String, String> {
        val city = localizedCityName(id, locale)
        val entry = zones[id] ?: return city to continent(id, locale)
        if (locale.language == "vi") {
            return entry.vietnameseCity to (countries[entry.countryCode] ?: entry.countryCode)
        }
        val country = Locale("", entry.countryCode).getDisplayCountry(locale)
        return city to country.ifBlank { entry.countryCode }
    }

    /** Whether a saved city name is still the app-provided name and can be localized again. */
    fun isDefaultName(id: String, city: String): Boolean = city in
        knownCityNames.computeIfAbsent(id) {
            buildSet {
                add(englishName(id))
                zones[id]?.vietnameseCity?.let(::add)
                supportedLocales.forEach { locale -> add(localizedCityName(id, locale)) }
            }
        }

    private fun localizedCityName(id: String, locale: Locale): String =
        localizedZoneNames.computeIfAbsent(locale) { TimeZoneNames.getInstance(it) }
            .getExemplarLocationName(id)
            ?.takeIf(String::isNotBlank)
            ?: englishName(id)

    /** Bỏ dấu, hạ chữ thường, đ → d: để gõ "ha noi" vẫn tìm ra "Hà Nội". */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('đ', 'd').replace('Đ', 'D')
            .lowercase()

    private const val COUNTRIES = "AD=Andorra;AE=Các Tiểu vương quốc Ả Rập Thống nhất;AF=Afghanistan;AG=Antigua và Barbuda;AI=Anguilla;AL=Albania;AM=Armenia;AO=Angola;AQ=Nam Cực;AR=Argentina;AS=Samoa thuộc Mỹ;AT=Áo;AU=Úc;AW=Aruba;AX=Åland;AZ=Azerbaijan;BA=Bosnia và Herzegovina;BB=Barbados;BD=Bangladesh;BE=Bỉ;BF=Burkina Faso;BG=Bulgaria;BH=Bahrain;BI=Burundi;BJ=Benin;BL=Saint-Barthélemy;BM=Bermuda;BN=Brunei;BO=Bolivia;BQ=Hà Lan Caribe;BR=Brazil;BS=Bahamas;BT=Bhutan;BW=Botswana;BY=Belarus;BZ=Belize;CA=Canada;CC=Quần đảo Cocos;CD=CHDC Congo;CF=Cộng hòa Trung Phi;CG=Cộng hòa Congo;CH=Thụy Sĩ;CI=Bờ Biển Ngà;CK=Quần đảo Cook;CL=Chile;CM=Cameroon;CN=Trung Quốc;CO=Colombia;CR=Costa Rica;CU=Cuba;CV=Cabo Verde;CW=Curaçao;CX=Đảo Giáng Sinh;CY=Síp;CZ=Séc;DE=Đức;DJ=Djibouti;DK=Đan Mạch;DM=Dominica;DO=Cộng hòa Dominica;DZ=Algeria;EC=Ecuador;EE=Estonia;EG=Ai Cập;EH=Tây Sahara;ER=Eritrea;ES=Tây Ban Nha;ET=Ethiopia;FI=Phần Lan;FJ=Fiji;FK=Quần đảo Falkland;FM=Micronesia;FO=Quần đảo Faroe;FR=Pháp;GA=Gabon;GB=Vương quốc Anh;GD=Grenada;GE=Georgia;GF=Guyane thuộc Pháp;GG=Guernsey;GH=Ghana;GI=Gibraltar;GL=Greenland;GM=Gambia;GN=Guinea;GP=Guadeloupe;GQ=Guinea Xích đạo;GR=Hy Lạp;GS=Nam Georgia;GT=Guatemala;GU=Guam;GW=Guinea-Bissau;GY=Guyana;HK=Hồng Kông;HN=Honduras;HR=Croatia;HT=Haiti;HU=Hungary;ID=Indonesia;IE=Ireland;IL=Israel;IM=Đảo Man;IN=Ấn Độ;IO=Lãnh thổ Ấn Độ Dương thuộc Anh;IQ=Iraq;IR=Iran;IS=Iceland;IT=Ý;JE=Jersey;JM=Jamaica;JO=Jordan;JP=Nhật Bản;KE=Kenya;KG=Kyrgyzstan;KH=Campuchia;KI=Kiribati;KM=Comoros;KN=Saint Kitts và Nevis;KP=Triều Tiên;KR=Hàn Quốc;KW=Kuwait;KY=Quần đảo Cayman;KZ=Kazakhstan;LA=Lào;LB=Liban;LC=Saint Lucia;LI=Liechtenstein;LK=Sri Lanka;LR=Liberia;LS=Lesotho;LT=Litva;LU=Luxembourg;LV=Latvia;LY=Libya;MA=Maroc;MC=Monaco;MD=Moldova;ME=Montenegro;MF=Saint-Martin;MG=Madagascar;MH=Quần đảo Marshall;MK=Bắc Macedonia;ML=Mali;MM=Myanmar;MN=Mông Cổ;MO=Ma Cao;MP=Quần đảo Bắc Mariana;MQ=Martinique;MR=Mauritania;MS=Montserrat;MT=Malta;MU=Mauritius;MV=Maldives;MW=Malawi;MX=Mexico;MY=Malaysia;MZ=Mozambique;NA=Namibia;NC=New Caledonia;NE=Niger;NF=Đảo Norfolk;NG=Nigeria;NI=Nicaragua;NL=Hà Lan;NO=Na Uy;NP=Nepal;NR=Nauru;NU=Niue;NZ=New Zealand;OM=Oman;PA=Panama;PE=Peru;PF=Polynesia thuộc Pháp;PG=Papua New Guinea;PH=Philippines;PK=Pakistan;PL=Ba Lan;PM=Saint-Pierre và Miquelon;PN=Quần đảo Pitcairn;PR=Puerto Rico;PS=Palestine;PT=Bồ Đào Nha;PW=Palau;PY=Paraguay;QA=Qatar;RE=Réunion;RO=Romania;RS=Serbia;RU=Nga;RW=Rwanda;SA=Ả Rập Xê Út;SB=Quần đảo Solomon;SC=Seychelles;SD=Sudan;SE=Thụy Điển;SG=Singapore;SH=Saint Helena;SI=Slovenia;SJ=Svalbard và Jan Mayen;SK=Slovakia;SL=Sierra Leone;SM=San Marino;SN=Senegal;SO=Somalia;SR=Suriname;SS=Nam Sudan;ST=São Tomé và Príncipe;SV=El Salvador;SX=Sint Maarten;SY=Syria;SZ=Eswatini;TC=Turks và Caicos;TD=Chad;TF=Vùng đất phía Nam thuộc Pháp;TG=Togo;TH=Thái Lan;TJ=Tajikistan;TK=Tokelau;TL=Đông Timor;TM=Turkmenistan;TN=Tunisia;TO=Tonga;TR=Thổ Nhĩ Kỳ;TT=Trinidad và Tobago;TV=Tuvalu;TW=Đài Loan;TZ=Tanzania;UA=Ukraine;UG=Uganda;UM=Tiểu đảo xa của Hoa Kỳ;US=Hoa Kỳ;UY=Uruguay;UZ=Uzbekistan;VA=Vatican;VC=Saint Vincent và Grenadines;VE=Venezuela;VG=Quần đảo Virgin thuộc Anh;VI=Quần đảo Virgin thuộc Mỹ;VN=Việt Nam;VU=Vanuatu;WF=Wallis và Futuna;WS=Samoa;YE=Yemen;YT=Mayotte;ZA=Nam Phi;ZM=Zambia;ZW=Zimbabwe"

    private const val ZONES = """
Africa/Abidjan=~|CI
Africa/Accra=~|GH
Africa/Addis_Ababa=~|ET
Africa/Algiers=An-giê|DZ
Africa/Asmara=~|ER
Africa/Bamako=~|ML
Africa/Bangui=~|CF
Africa/Banjul=~|GM
Africa/Bissau=~|GW
Africa/Blantyre=~|MW
Africa/Brazzaville=~|CG
Africa/Bujumbura=~|BI
Africa/Cairo=~|EG
Africa/Casablanca=~|MA
Africa/Ceuta=~|ES
Africa/Conakry=~|GN
Africa/Dakar=~|SN
Africa/Dar_es_Salaam=~|TZ
Africa/Djibouti=~|DJ
Africa/Douala=~|CM
Africa/El_Aaiun=~|EH
Africa/Freetown=~|SL
Africa/Gaborone=~|BW
Africa/Harare=~|ZW
Africa/Johannesburg=~|ZA
Africa/Juba=~|SS
Africa/Kampala=~|UG
Africa/Khartoum=~|SD
Africa/Kigali=~|RW
Africa/Kinshasa=~|CD
Africa/Lagos=~|NG
Africa/Libreville=~|GA
Africa/Lome=Lomé|TG
Africa/Luanda=~|AO
Africa/Lubumbashi=~|CD
Africa/Lusaka=~|ZM
Africa/Malabo=~|GQ
Africa/Maputo=~|MZ
Africa/Maseru=~|LS
Africa/Mbabane=~|SZ
Africa/Mogadishu=~|SO
Africa/Monrovia=~|LR
Africa/Nairobi=~|KE
Africa/Ndjamena=N'Djamena|TD
Africa/Niamey=~|NE
Africa/Nouakchott=~|MR
Africa/Ouagadougou=~|BF
Africa/Porto-Novo=~|BJ
Africa/Sao_Tome=São Tomé|ST
Africa/Timbuktu=~|ML
Africa/Tripoli=Tripoli|LY
Africa/Tunis=~|TN
Africa/Windhoek=~|NA
America/Adak=~|US
America/Anchorage=~|US
America/Anguilla=~|AI
America/Antigua=~|AG
America/Araguaina=~|BR
America/Argentina/Buenos_Aires=~|AR
America/Argentina/Catamarca=~|AR
America/Argentina/Cordoba=Córdoba|AR
America/Argentina/Jujuy=~|AR
America/Argentina/La_Rioja=~|AR
America/Argentina/Mendoza=~|AR
America/Argentina/Rio_Gallegos=~|AR
America/Argentina/Salta=~|AR
America/Argentina/San_Juan=~|AR
America/Argentina/San_Luis=~|AR
America/Argentina/Tucuman=Tucumán|AR
America/Argentina/Ushuaia=~|AR
America/Aruba=~|AW
America/Asuncion=Asunción|PY
America/Atikokan=~|CA
America/Atka=Adak|US
America/Bahia=~|BR
America/Bahia_Banderas=~|MX
America/Barbados=~|BB
America/Belem=Belém|BR
America/Belize=~|BZ
America/Blanc-Sablon=~|CA
America/Boa_Vista=~|BR
America/Bogota=Bogotá|CO
America/Boise=~|US
America/Cambridge_Bay=~|CA
America/Campo_Grande=~|BR
America/Cancun=Cancún|MX
America/Caracas=~|VE
America/Cayenne=~|GF
America/Cayman=Quần đảo Cayman|KY
America/Chicago=~|US
America/Chihuahua=~|MX
America/Ciudad_Juarez=Ciudad Juárez|MX
America/Coral_Harbour=~|CA
America/Costa_Rica=~|CR
America/Coyhaique=~|CL
America/Creston=~|CA
America/Cuiaba=Cuiabá|BR
America/Curacao=Curaçao|CW
America/Danmarkshavn=~|GL
America/Dawson=~|CA
America/Dawson_Creek=~|CA
America/Denver=~|US
America/Detroit=~|US
America/Dominica=~|DM
America/Edmonton=~|CA
America/Eirunepe=~|BR
America/El_Salvador=~|SV
America/Ensenada=Ensenada|MX
America/Fort_Nelson=~|CA
America/Fortaleza=~|BR
America/Glace_Bay=~|CA
America/Goose_Bay=~|CA
America/Grand_Turk=~|TC
America/Grenada=~|GD
America/Guadeloupe=~|GP
America/Guatemala=~|GT
America/Guayaquil=~|EC
America/Guyana=Georgetown|GY
America/Halifax=~|CA
America/Havana=La Habana|CU
America/Hermosillo=~|MX
America/Indiana/Indianapolis=Indianapolis|US
America/Indiana/Knox=~|US
America/Indiana/Marengo=~|US
America/Indiana/Petersburg=~|US
America/Indiana/Tell_City=~|US
America/Indiana/Vevay=~|US
America/Indiana/Vincennes=~|US
America/Indiana/Winamac=~|US
America/Inuvik=~|CA
America/Iqaluit=~|CA
America/Jamaica=Kingston|JM
America/Juneau=~|US
America/Kentucky/Louisville=Louisville|US
America/Kentucky/Monticello=~|US
America/Kralendijk=~|BQ
America/La_Paz=~|BO
America/Lima=~|PE
America/Los_Angeles=~|US
America/Lower_Princes=~|SX
America/Maceio=Maceió|BR
America/Managua=~|NI
America/Manaus=~|BR
America/Marigot=~|MF
America/Martinique=~|MQ
America/Matamoros=~|MX
America/Mazatlan=Mazatlán|MX
America/Menominee=~|US
America/Merida=Mérida|MX
America/Metlakatla=~|US
America/Mexico_City=Thành phố Mexico|MX
America/Miquelon=~|PM
America/Moncton=~|CA
America/Monterrey=~|MX
America/Montevideo=~|UY
America/Montreal=~|CA
America/Montserrat=~|MS
America/Nassau=~|BS
America/New_York=New York|US
America/Nipigon=~|CA
America/Nome=~|US
America/Noronha=~|BR
America/North_Dakota/Beulah=~|US
America/North_Dakota/Center=~|US
America/North_Dakota/New_Salem=~|US
America/Nuuk=~|GL
America/Ojinaga=~|MX
America/Panama=Panama|PA
America/Pangnirtung=~|CA
America/Paramaribo=~|SR
America/Phoenix=~|US
America/Port-au-Prince=~|HT
America/Port_of_Spain=~|TT
America/Porto_Acre=Rio Branco|BR
America/Porto_Velho=~|BR
America/Puerto_Rico=~|PR
America/Punta_Arenas=~|CL
America/Rainy_River=~|CA
America/Rankin_Inlet=~|CA
America/Recife=~|BR
America/Regina=~|CA
America/Resolute=~|CA
America/Rio_Branco=~|BR
America/Santa_Isabel=~|MX
America/Santarem=Santarém|BR
America/Santiago=~|CL
America/Santo_Domingo=~|DO
America/Sao_Paulo=São Paulo|BR
America/Scoresbysund=~|GL
America/Shiprock=~|US
America/Sitka=~|US
America/St_Barthelemy=Saint-Barthélemy|BL
America/St_Johns=~|CA
America/St_Kitts=~|KN
America/St_Lucia=~|LC
America/St_Thomas=~|VI
America/St_Vincent=~|VC
America/Swift_Current=~|CA
America/Tegucigalpa=~|HN
America/Thule=~|GL
America/Thunder_Bay=~|CA
America/Tijuana=~|MX
America/Toronto=~|CA
America/Tortola=~|VG
America/Vancouver=~|CA
America/Virgin=~|VI
America/Whitehorse=~|CA
America/Winnipeg=~|CA
America/Yakutat=~|US
America/Yellowknife=~|CA
Antarctica/Casey=Trạm Casey|AQ
Antarctica/Davis=Trạm Davis|AQ
Antarctica/DumontDUrville=Trạm Dumont d'Urville|AQ
Antarctica/Macquarie=Đảo Macquarie|AU
Antarctica/Mawson=Trạm Mawson|AQ
Antarctica/McMurdo=Trạm McMurdo|AQ
Antarctica/Palmer=Trạm Palmer|AQ
Antarctica/Rothera=Trạm Rothera|AQ
Antarctica/Syowa=Trạm Syowa|AQ
Antarctica/Troll=Trạm Troll|AQ
Antarctica/Vostok=Trạm Vostok|AQ
Arctic/Longyearbyen=~|SJ
Asia/Aden=~|YE
Asia/Almaty=~|KZ
Asia/Amman=~|JO
Asia/Anadyr=~|RU
Asia/Aqtau=~|KZ
Asia/Aqtobe=~|KZ
Asia/Ashgabat=~|TM
Asia/Atyrau=~|KZ
Asia/Baghdad=~|IQ
Asia/Bahrain=Manama|BH
Asia/Baku=~|AZ
Asia/Bangkok=Băng Cốc|TH
Asia/Barnaul=~|RU
Asia/Beirut=~|LB
Asia/Bishkek=~|KG
Asia/Brunei=Bandar Seri Begawan|BN
Asia/Chita=~|RU
Asia/Choibalsan=~|MN
Asia/Chongqing=Trùng Khánh|CN
Asia/Colombo=~|LK
Asia/Damascus=Damascus|SY
Asia/Dhaka=~|BD
Asia/Dili=~|TL
Asia/Dubai=~|AE
Asia/Dushanbe=~|TJ
Asia/Famagusta=~|CY
Asia/Gaza=~|PS
Asia/Harbin=Cáp Nhĩ Tân|CN
Asia/Hebron=~|PS
Asia/Ho_Chi_Minh=TP. Hồ Chí Minh|VN
Asia/Hong_Kong=Hồng Kông|HK
Asia/Hovd=~|MN
Asia/Irkutsk=~|RU
Asia/Istanbul=Istanbul|TR
Asia/Jakarta=~|ID
Asia/Jayapura=~|ID
Asia/Jerusalem=Jerusalem|IL
Asia/Kabul=~|AF
Asia/Kamchatka=~|RU
Asia/Karachi=~|PK
Asia/Kashgar=Kashgar|CN
Asia/Kathmandu=~|NP
Asia/Khandyga=~|RU
Asia/Kolkata=~|IN
Asia/Krasnoyarsk=~|RU
Asia/Kuala_Lumpur=~|MY
Asia/Kuching=~|MY
Asia/Kuwait=~|KW
Asia/Macau=Ma Cao|MO
Asia/Magadan=~|RU
Asia/Makassar=~|ID
Asia/Manila=~|PH
Asia/Muscat=~|OM
Asia/Nicosia=~|CY
Asia/Novokuznetsk=~|RU
Asia/Novosibirsk=~|RU
Asia/Omsk=~|RU
Asia/Oral=~|KZ
Asia/Phnom_Penh=Phnôm Pênh|KH
Asia/Pontianak=~|ID
Asia/Pyongyang=Bình Nhưỡng|KP
Asia/Qatar=Doha|QA
Asia/Qostanay=~|KZ
Asia/Qyzylorda=~|KZ
Asia/Riyadh=~|SA
Asia/Sakhalin=~|RU
Asia/Samarkand=~|UZ
Asia/Seoul=~|KR
Asia/Shanghai=Thượng Hải|CN
Asia/Singapore=~|SG
Asia/Srednekolymsk=~|RU
Asia/Taipei=Đài Bắc|TW
Asia/Tashkent=~|UZ
Asia/Tbilisi=~|GE
Asia/Tehran=~|IR
Asia/Tel_Aviv=Tel Aviv|IL
Asia/Thimphu=~|BT
Asia/Tokyo=~|JP
Asia/Tomsk=~|RU
Asia/Ulaanbaatar=~|MN
Asia/Urumqi=Ô-rum-xi|CN
Asia/Ust-Nera=~|RU
Asia/Vientiane=Viêng Chăn|LA
Asia/Vladivostok=~|RU
Asia/Yakutsk=~|RU
Asia/Yangon=~|MM
Asia/Yekaterinburg=~|RU
Asia/Yerevan=~|AM
Atlantic/Azores=Quần đảo Azores|PT
Atlantic/Bermuda=~|BM
Atlantic/Canary=Quần đảo Canary|ES
Atlantic/Cape_Verde=Cabo Verde|CV
Atlantic/Faroe=Quần đảo Faroe|FO
Atlantic/Jan_Mayen=~|SJ
Atlantic/Madeira=~|PT
Atlantic/Reykjavik=~|IS
Atlantic/South_Georgia=Nam Georgia|GS
Atlantic/St_Helena=Saint Helena|SH
Atlantic/Stanley=~|FK
Australia/Adelaide=~|AU
Australia/Brisbane=~|AU
Australia/Broken_Hill=~|AU
Australia/Canberra=~|AU
Australia/Currie=~|AU
Australia/Darwin=~|AU
Australia/Eucla=~|AU
Australia/Hobart=~|AU
Australia/Lindeman=Đảo Lindeman|AU
Australia/Lord_Howe=Đảo Lord Howe|AU
Australia/Melbourne=~|AU
Australia/Perth=~|AU
Australia/Sydney=~|AU
Australia/Yancowinna=Broken Hill|AU
Europe/Amsterdam=~|NL
Europe/Andorra=~|AD
Europe/Astrakhan=~|RU
Europe/Athens=A-ten|GR
Europe/Belfast=~|GB
Europe/Belgrade=~|RS
Europe/Berlin=~|DE
Europe/Bratislava=~|SK
Europe/Brussels=~|BE
Europe/Bucharest=~|RO
Europe/Budapest=~|HU
Europe/Busingen=Büsingen|DE
Europe/Chisinau=Chișinău|MD
Europe/Copenhagen=~|DK
Europe/Dublin=~|IE
Europe/Gibraltar=~|GI
Europe/Guernsey=~|GG
Europe/Helsinki=~|FI
Europe/Isle_of_Man=Đảo Man|IM
Europe/Istanbul=Istanbul|TR
Europe/Jersey=~|JE
Europe/Kaliningrad=~|RU
Europe/Kirov=~|RU
Europe/Kyiv=~|UA
Europe/Lisbon=~|PT
Europe/Ljubljana=~|SI
Europe/London=Luân Đôn|GB
Europe/Luxembourg=~|LU
Europe/Madrid=~|ES
Europe/Malta=Valletta|MT
Europe/Mariehamn=~|AX
Europe/Minsk=~|BY
Europe/Monaco=~|MC
Europe/Moscow=Mát-xcơ-va|RU
Europe/Nicosia=~|CY
Europe/Oslo=~|NO
Europe/Paris=~|FR
Europe/Podgorica=~|ME
Europe/Prague=~|CZ
Europe/Riga=~|LV
Europe/Rome=Rô-ma|IT
Europe/Samara=~|RU
Europe/San_Marino=~|SM
Europe/Sarajevo=~|BA
Europe/Saratov=~|RU
Europe/Simferopol=~|UA
Europe/Skopje=~|MK
Europe/Sofia=~|BG
Europe/Stockholm=~|SE
Europe/Tallinn=~|EE
Europe/Tirane=~|AL
Europe/Tiraspol=~|MD
Europe/Ulyanovsk=~|RU
Europe/Vaduz=~|LI
Europe/Vatican=Vatican|VA
Europe/Vienna=Viên|AT
Europe/Vilnius=~|LT
Europe/Volgograd=~|RU
Europe/Warsaw=Vác-sa-va|PL
Europe/Zagreb=~|HR
Europe/Zurich=Zürich|CH
Indian/Antananarivo=~|MG
Indian/Chagos=Quần đảo Chagos|IO
Indian/Christmas=Đảo Giáng Sinh|CX
Indian/Cocos=Quần đảo Cocos|CC
Indian/Comoro=Moroni|KM
Indian/Kerguelen=Quần đảo Kerguelen|TF
Indian/Mahe=Mahé|SC
Indian/Maldives=Malé|MV
Indian/Mauritius=Port Louis|MU
Indian/Mayotte=~|YT
Indian/Reunion=Réunion|RE
Pacific/Apia=~|WS
Pacific/Auckland=~|NZ
Pacific/Bougainville=~|PG
Pacific/Chatham=Quần đảo Chatham|NZ
Pacific/Chuuk=~|FM
Pacific/Easter=Đảo Phục Sinh|CL
Pacific/Efate=~|VU
Pacific/Fakaofo=~|TK
Pacific/Fiji=Suva|FJ
Pacific/Funafuti=~|TV
Pacific/Galapagos=Quần đảo Galápagos|EC
Pacific/Gambier=Quần đảo Gambier|PF
Pacific/Guadalcanal=~|SB
Pacific/Guam=~|GU
Pacific/Honolulu=~|US
Pacific/Johnston=Đảo Johnston|UM
Pacific/Kanton=Đảo Kanton|KI
Pacific/Kiritimati=~|KI
Pacific/Kosrae=~|FM
Pacific/Kwajalein=~|MH
Pacific/Majuro=~|MH
Pacific/Marquesas=Quần đảo Marquises|PF
Pacific/Midway=Đảo Midway|UM
Pacific/Nauru=~|NR
Pacific/Niue=~|NU
Pacific/Norfolk=Đảo Norfolk|NF
Pacific/Noumea=Nouméa|NC
Pacific/Pago_Pago=~|AS
Pacific/Palau=Ngerulmud|PW
Pacific/Pitcairn=Quần đảo Pitcairn|PN
Pacific/Pohnpei=~|FM
Pacific/Port_Moresby=~|PG
Pacific/Rarotonga=~|CK
Pacific/Saipan=~|MP
Pacific/Samoa=Pago Pago|AS
Pacific/Tahiti=~|PF
Pacific/Tarawa=~|KI
Pacific/Tongatapu=~|TO
Pacific/Wake=Đảo Wake|UM
Pacific/Wallis=Wallis|WF
Pacific/Yap=~|FM
"""
}
