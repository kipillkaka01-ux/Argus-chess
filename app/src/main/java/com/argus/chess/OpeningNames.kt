package com.argus.chess

/** Русские названия семейств дебютов для базы lichess (варианты остаются как в оригинале). */
object OpeningNames {

    private val FAMILY = linkedMapOf(
        "Sicilian Defense" to "Сицилианская защита",
        "French Defense" to "Французская защита",
        "Caro-Kann Defense" to "Защита Каро-Канн",
        "Italian Game" to "Итальянская партия",
        "Ruy Lopez" to "Испанская партия",
        "Scotch Game" to "Шотландская партия",
        "Petrov's Defense" to "Русская партия",
        "Russian Game" to "Русская партия",
        "Philidor Defense" to "Защита Филидора",
        "Queen's Gambit Declined" to "Отказанный ферзевый гамбит",
        "Queen's Gambit Accepted" to "Принятый ферзевый гамбит",
        "Queen's Gambit" to "Ферзевый гамбит",
        "Semi-Slav Defense" to "Полуславянская защита",
        "Slav Defense" to "Славянская защита",
        "King's Indian Defense" to "Староиндийская защита",
        "King's Indian Attack" to "Староиндийское начало",
        "Nimzo-Indian Defense" to "Защита Нимцовича (индийская)",
        "Queen's Indian Defense" to "Новоиндийская защита",
        "Old Indian Defense" to "Древнеиндийская защита",
        "Bogo-Indian Defense" to "Защита Боголюбова",
        "Indian Defense" to "Индийская защита",
        "Grünfeld Defense" to "Защита Грюнфельда",
        "Benoni Defense" to "Защита Бенони",
        "Benko Gambit" to "Гамбит Волги",
        "Dutch Defense" to "Голландская защита",
        "English Opening" to "Английское начало",
        "Réti Opening" to "Дебют Рети",
        "Catalan Opening" to "Каталонское начало",
        "Pirc Defense" to "Защита Пирца",
        "Modern Defense" to "Современная защита",
        "Alekhine Defense" to "Защита Алёхина",
        "Scandinavian Defense" to "Скандинавская защита",
        "Nimzowitsch Defense" to "Защита Нимцовича",
        "Owen Defense" to "Защита Оуэна",
        "Vienna Game" to "Венская партия",
        "King's Gambit Accepted" to "Принятый королевский гамбит",
        "King's Gambit Declined" to "Отказанный королевский гамбит",
        "King's Gambit" to "Королевский гамбит",
        "Bishop's Opening" to "Дебют слона",
        "Four Knights Game" to "Партия четырёх коней",
        "Three Knights Opening" to "Партия трёх коней",
        "Ponziani Opening" to "Дебют Понциани",
        "Center Game" to "Центральный дебют",
        "Danish Gambit" to "Датский гамбит",
        "Latvian Gambit" to "Латышский гамбит",
        "Elephant Gambit" to "Гамбит слона",
        "Englund Gambit" to "Гамбит Энглунда",
        "Budapest Defense" to "Будапештский гамбит",
        "Trompowsky Attack" to "Атака Тромповского",
        "Blackmar-Diemer Gambit" to "Гамбит Блэкмар-Димера",
        "Richter-Veresov Attack" to "Атака Ричтера-Вересова",
        "Tarrasch Defense" to "Защита Тарраша",
        "Bird Opening" to "Дебют Берда",
        "Nimzo-Larsen Attack" to "Дебют Ларсена",
        "Polish Opening" to "Дебют Сокольского",
        "Hungarian Opening" to "Венгерское начало",
        "Grob Opening" to "Дебют Гроба",
        "Zukertort Opening" to "Дебют Цукерторта",
        "Queen's Pawn Game" to "Дебют ферзевой пешки",
        "King's Pawn Game" to "Дебют королевской пешки",
        "King's Knight Opening" to "Дебют королевского коня",
        "Van't Kruijs Opening" to "Дебют ван Круйса",
        "Mieses Opening" to "Дебют Мизеса",
        "Borg Defense" to "Защита Борга",
        "Rat Defense" to "Крысиная защита",
        "St. George Defense" to "Защита Святого Георгия",
        "Horwitz Defense" to "Защита Горвица",
        "Rapport-Jobava System" to "Система Раппорта-Джобавы",
        "Colle System" to "Система Колле",
        "London System" to "Лондонская система",
        "Kangaroo Defense" to "Защита кенгуру",
        "Robatsch Defense" to "Защита Робача"
    )

    private val PHRASES = linkedMapOf(
        "London System" to "Лондонская система",
        "Colle System" to "система Колле",
        "Two Knights Defense" to "защита двух коней",
        "Giuoco Piano" to "Джуоко пиано",
        "Berlin Defense" to "берлинская защита",
        "Exchange Variation" to "разменный вариант",
        "Advance Variation" to "система продвижения",
        "Main Line" to "основная линия",
        "Accelerated Dragon" to "ускоренный дракон",
        "Dragon Variation" to "вариант дракона",
        "Najdorf Variation" to "вариант Найдорфа",
        "Fried Liver Attack" to "атака Фегателло"
    )

    fun ru(name: String): String {
        val fam = name.substringBefore(':').trim()
        var rest = if (name.contains(':')) name.substringAfter(':').trim() else ""
        val famRu = FAMILY[fam] ?: fam
        for ((en, r) in PHRASES) rest = rest.replace(en, r)
        return if (rest.isEmpty()) famRu else "$famRu: $rest"
    }
}
