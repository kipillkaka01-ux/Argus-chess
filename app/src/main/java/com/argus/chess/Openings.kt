package com.argus.chess

/** Дебютная книга: основные линии с русскими названиями. */
object Openings {

    class Line(val name: String, val sans: List<String>)

    private val RAW = listOf(
        "Дебют королевской пешки" to "e4",
        "Дебют ферзевой пешки" to "d4",
        "Английское начало" to "c4",
        "Дебют Рети" to "Nf3",
        "Открытый дебют" to "e4 e5",
        "Дебют королевского коня" to "e4 e5 Nf3",
        "Дебют королевского коня" to "e4 e5 Nf3 Nc6",
        "Итальянская партия" to "e4 e5 Nf3 Nc6 Bc4",
        "Итальянская партия: Джуоко пиано" to "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4 exd4 cxd4 Bb4+",
        "Итальянская партия: тихий вариант" to "e4 e5 Nf3 Nc6 Bc4 Bc5 d3 Nf6 c3 d6 O-O O-O",
        "Итальянская партия: тихий вариант" to "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O",
        "Гамбит Эванса" to "e4 e5 Nf3 Nc6 Bc4 Bc5 b4 Bxb4 c3 Ba5 d4",
        "Защита двух коней" to "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Na5 Bb5+ c6 dxc6 bxc6 Be2 h6 Nf3 e4 Ne5",
        "Защита двух коней: атака Фегателло" to "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Nxd5 Nxf7 Kxf7 Qf3+ Ke6 Nc3",
        "Защита двух коней: спокойный вариант" to "e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Be7 O-O O-O",
        "Венгерская защита" to "e4 e5 Nf3 Nc6 Bc4 Be7",
        "Испанская партия" to "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O h3",
        "Испанская партия: атака Маршалла" to "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 O-O c3 d5 exd5 Nxd5 Nxe5 Nxe5 Rxe5 c6",
        "Испанская партия: берлинская защита" to "e4 e5 Nf3 Nc6 Bb5 Nf6 O-O Nxe4 d4 Nd6 Bxc6 dxc6 dxe5 Nf5 Qxd8+ Kxd8",
        "Испанская партия: разменный вариант" to "e4 e5 Nf3 Nc6 Bb5 a6 Bxc6 dxc6 O-O f6 d4 exd4 Nxd4",
        "Шотландская партия" to "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Nf6 Nxc6 bxc6 e5 Qe7 Qe2 Nd5 c4",
        "Шотландская партия" to "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Bc5 Be3 Qf6 c3 Nge7",
        "Шотландский гамбит" to "e4 e5 Nf3 Nc6 d4 exd4 Bc4",
        "Партия четырёх коней" to "e4 e5 Nf3 Nc6 Nc3 Nf6 Bb5 Bb4 O-O O-O d3 d6",
        "Шотландская партия четырёх коней" to "e4 e5 Nf3 Nc6 Nc3 Nf6 d4 exd4 Nxd4",
        "Дебют Понциани" to "e4 e5 Nf3 Nc6 c3 Nf6 d4 Nxe4",
        "Русская партия" to "e4 e5 Nf3 Nf6 Nxe5 d6 Nf3 Nxe4 d4 d5",
        "Русская партия" to "e4 e5 Nf3 Nf6 d4 Nxe4 Bd3 d5",
        "Гамбит Стаффорда" to "e4 e5 Nf3 Nf6 Nxe5 Nc6 Nxc6 dxc6 d3 Bc5",
        "Защита Филидора" to "e4 e5 Nf3 d6 d4 Nf6 Nc3 Nbd7",
        "Латышский гамбит" to "e4 e5 Nf3 f5",
        "Венская партия" to "e4 e5 Nc3 Nf6 f4 d5 fxe5 Nxe4",
        "Венская партия" to "e4 e5 Nc3 Nc6 Bc4 Bc5",
        "Королевский гамбит" to "e4 e5 f4 exf4 Nf3 g5 h4 g4 Ne5",
        "Отказанный королевский гамбит" to "e4 e5 f4 Bc5",
        "Дебют слона" to "e4 e5 Bc4 Nf6 d3 c6",
        "Центральный дебют" to "e4 e5 d4 exd4 Qxd4 Nc6 Qe3",
        "Датский гамбит" to "e4 e5 d4 exd4 c3",
        "Ранний выход ферзя" to "e4 e5 Qh5 Nc6 Bc4 g6 Qf3 Nf6",
        "Сицилианская защита" to "e4 c5",
        "Сицилианская защита" to "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3",
        "Сицилианская защита: вариант Найдорфа" to "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3 e5 Nb3 Be6 f3",
        "Сицилианская защита: вариант Найдорфа" to "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Bg5 e6 f4",
        "Сицилианская защита: вариант дракона" to "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6 Be3 Bg7 f3 O-O Qd2 Nc6 Bc4",
        "Сицилианская защита: шевенингенский вариант" to "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 e6 Be2",
        "Сицилианская защита: атака Рихтера-Раузера" to "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 Nc6 Bg5",
        "Сицилианская защита: вариант Свешникова" to "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6 Nc3 e5 Ndb5 d6 Bg5 a6 Na3 b5",
        "Сицилианская защита: ускоренный дракон" to "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 g6 c4",
        "Сицилианская защита: вариант Тайманова" to "e4 c5 Nf3 e6 d4 cxd4 Nxd4 Nc6 Nc3 Qc7",
        "Сицилианская защита: вариант Паульсена" to "e4 c5 Nf3 e6 d4 cxd4 Nxd4 a6",
        "Сицилианская защита: вариант Алапина" to "e4 c5 c3 Nf6 e5 Nd5 d4 cxd4 Nf3 Nc6 cxd4 d6",
        "Сицилианская защита: вариант Алапина" to "e4 c5 c3 d5 exd5 Qxd5 d4 Nf6 Nf3",
        "Сицилианская защита: закрытый вариант" to "e4 c5 Nc3 Nc6 g3 g6 Bg2 Bg7 d3 d6",
        "Сицилианская защита: атака Гран-при" to "e4 c5 Nc3 Nc6 f4 g6 Nf3 Bg7",
        "Сицилианская защита: вариант Россолимо" to "e4 c5 Nf3 Nc6 Bb5 g6 O-O Bg7 Re1",
        "Сицилианская защита: московский вариант" to "e4 c5 Nf3 d6 Bb5+ Bd7 Bxd7+ Qxd7",
        "Сицилианская защита: гамбит Смит-Морра" to "e4 c5 d4 cxd4 c3 dxc3 Nxc3 Nc6 Nf3 d6 Bc4",
        "Французская защита" to "e4 e6 d4 d5",
        "Французская защита: вариант Винавера" to "e4 e6 d4 d5 Nc3 Bb4 e5 c5 a3 Bxc3+ bxc3 Ne7",
        "Французская защита: классический вариант" to "e4 e6 d4 d5 Nc3 Nf6 Bg5 Be7 e5 Nfd7",
        "Французская защита: вариант Стейница" to "e4 e6 d4 d5 Nc3 Nf6 e5 Nfd7 f4 c5 Nf3 Nc6 Be3",
        "Французская защита: вариант Рубинштейна" to "e4 e6 d4 d5 Nc3 dxe4 Nxe4 Nd7 Nf3 Ngf6",
        "Французская защита: вариант Тарраша" to "e4 e6 d4 d5 Nd2 c5 exd5 Qxd5 Ngf3 cxd4 Bc4",
        "Французская защита: система продвижения" to "e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3 Qb6 a3",
        "Французская защита: разменный вариант" to "e4 e6 d4 d5 exd5 exd5 Nf3 Nf6 Bd3",
        "Защита Каро-Канн" to "e4 c6 d4 d5",
        "Защита Каро-Канн: классический вариант" to "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6 Nf3 Nd7 h5",
        "Защита Каро-Канн: вариант Карпова" to "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Nd7 Nf3 Ngf6",
        "Защита Каро-Канн: система продвижения" to "e4 c6 d4 d5 e5 Bf5 Nf3 e6 Be2 c5",
        "Защита Каро-Канн: разменный вариант" to "e4 c6 d4 d5 exd5 cxd5 Bd3 Nc6 c3 Nf6 Bf4",
        "Защита Каро-Канн: атака Панова" to "e4 c6 d4 d5 exd5 cxd5 c4 Nf6 Nc3 e6 Nf3",
        "Защита Каро-Канн: вариант двух коней" to "e4 c6 Nc3 d5 Nf3 Bg4",
        "Скандинавская защита" to "e4 d5 exd5 Qxd5 Nc3 Qa5 d4 Nf6 Nf3 c6 Bc4 Bf5",
        "Скандинавская защита" to "e4 d5 exd5 Qxd5 Nc3 Qd6 d4 Nf6 Nf3 a6",
        "Скандинавская защита: вариант 2...Кf6" to "e4 d5 exd5 Nf6 d4 Nxd5 Nf3 g6",
        "Защита Пирца" to "e4 d6 d4 Nf6 Nc3 g6 f4 Bg7 Nf3 O-O",
        "Защита Пирца: классическая система" to "e4 d6 d4 Nf6 Nc3 g6 Nf3 Bg7 Be2 O-O O-O",
        "Современная защита" to "e4 g6 d4 Bg7 Nc3 d6 Be3",
        "Защита Алёхина" to "e4 Nf6 e5 Nd5 d4 d6 Nf3 Bg4 Be2 e6 O-O",
        "Защита Нимцовича" to "e4 Nc6 Nf3 d6 d4 Nf6 Nc3 Bg4",
        "Защита Оуэна" to "e4 b6 d4 Bb7 Bd3 e6",
        "Ферзевый гамбит" to "d4 d5 c4",
        "Закрытый дебют" to "d4 d5",
        "Принятый ферзевый гамбит" to "d4 d5 c4 dxc4 Nf3 Nf6 e3 e6 Bxc4 c5 O-O a6",
        "Отказанный ферзевый гамбит" to "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3 h6 Bh4 b6",
        "Отказанный ферзевый гамбит: разменный вариант" to "d4 d5 c4 e6 Nc3 Nf6 cxd5 exd5 Bg5 c6 e3 Be7 Bd3",
        "Защита Тарраша" to "d4 d5 c4 e6 Nc3 c5 cxd5 exd5 Nf3 Nc6 g3",
        "Славянская защита" to "d4 d5 c4 c6 Nf3 Nf6 Nc3 dxc4 a4 Bf5 e3 e6 Bxc4 Bb4 O-O",
        "Полуславянская защита" to "d4 d5 c4 c6 Nf3 Nf6 Nc3 e6 e3 Nbd7 Bd3 dxc4 Bxc4 b5",
        "Славянская защита: разменный вариант" to "d4 d5 c4 c6 cxd5 cxd5 Nc3 Nf6 Bf4 Nc6",
        "Контргамбит Альбина" to "d4 d5 c4 e5 dxe5 d4 Nf3 Nc6",
        "Защита Чигорина" to "d4 d5 c4 Nc6 Nc3 dxc4 Nf3 Nf6",
        "Лондонская система" to "d4 d5 Bf4 Nf6 e3 e6 Nf3 c5 c3 Nc6 Nbd2 Bd6 Bg3",
        "Лондонская система" to "d4 d5 Nf3 Nf6 Bf4 c5 e3 Nc6 c3",
        "Лондонская система" to "d4 Nf6 Bf4 g6 e3 Bg7 Nf3 O-O Be2 d6 h3",
        "Лондонская система" to "d4 Nf6 Nf3 d5 Bf4 e6 e3 c5 c3 Nc6 Nbd2",
        "Система Колле" to "d4 d5 Nf3 Nf6 e3 e6 Bd3 c5 c3 Nc6 Nbd2 Bd6 O-O O-O",
        "Атака Тромповского" to "d4 Nf6 Bg5 Ne4 Bf4 c5 f3 Qa5+ c3 Nf6",
        "Гамбит Блэкмар-Димера" to "d4 d5 e4 dxe4 Nc3 Nf6 f3 exf3 Nxf3",
        "Атака Вересова" to "d4 Nf6 Nc3 d5 Bg5",
        "Индийская защита" to "d4 Nf6 c4",
        "Нимцовичская защита" to "d4 Nf6 c4 e6 Nc3 Bb4 e3 O-O Bd3 d5 Nf3 c5 O-O",
        "Нимцовичская защита: система Капабланки" to "d4 Nf6 c4 e6 Nc3 Bb4 Qc2 O-O a3 Bxc3+ Qxc3 b6 Bg5 Bb7",
        "Новоиндийская защита" to "d4 Nf6 c4 e6 Nf3 b6 g3 Ba6 b3 Bb4+ Bd2 Be7 Bg2",
        "Каталонское начало" to "d4 Nf6 c4 e6 g3 d5 Bg2 Be7 Nf3 O-O O-O dxc4 Qc2 a6",
        "Защита Боголюбова" to "d4 Nf6 c4 e6 Nf3 Bb4+ Bd2 Qe7",
        "Староиндийская защита" to "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5 O-O Nc6 d5 Ne7",
        "Староиндийская защита: вариант Земиша" to "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 f3 O-O Be3 e5 d5",
        "Староиндийская защита: атака четырёх пешек" to "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 f4 O-O Nf3 c5 d5",
        "Защита Грюнфельда" to "d4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3 Bg7 Nf3 c5 Rb1",
        "Защита Грюнфельда: русская система" to "d4 Nf6 c4 g6 Nc3 d5 Nf3 Bg7 Qb3 dxc4 Qxc4 O-O e4",
        "Современная защита Бенони" to "d4 Nf6 c4 c5 d5 e6 Nc3 exd5 cxd5 d6 e4 g6 Nf3 Bg7 Be2 O-O",
        "Гамбит Волги" to "d4 Nf6 c4 c5 d5 b5 cxb5 a6 bxa6 Bxa6 Nc3 d6 e4",
        "Будапештский гамбит" to "d4 Nf6 c4 e5 dxe5 Ng4 Bf4 Nc6 Nf3 Bb4+",
        "Голландская защита" to "d4 f5 g3 Nf6 Bg2 e6 Nf3 Be7 O-O O-O c4 d6",
        "Голландская защита: ленинградский вариант" to "d4 f5 c4 Nf6 g3 g6 Bg2 Bg7 Nf3 O-O O-O d6",
        "Голландская защита: гамбит Стаунтона" to "d4 f5 e4 fxe4 Nc3 Nf6 Bg5",
        "Английское начало: обращённая сицилианская" to "c4 e5 Nc3 Nf6 Nf3 Nc6 g3 d5 cxd5 Nxd5 Bg2 Nb6",
        "Английское начало: симметричный вариант" to "c4 c5 Nc3 Nc6 g3 g6 Bg2 Bg7 Nf3",
        "Дебют Рети" to "Nf3 d5 c4 e6 g3 Nf6 Bg2 Be7 O-O O-O",
        "Староиндийское начало" to "Nf3 d5 g3 Nf6 Bg2 c5 O-O Nc6 d3 e5",
        "Староиндийское начало против французской" to "e4 e6 d3 d5 Nd2 Nf6 Ngf3 c5 g3 Nc6 Bg2",
        "Дебют Берда" to "f4 d5 Nf3 Nf6 e3 g6",
        "Дебют Ларсена" to "b3 e5 Bb2 Nc6 e3 d5",
        "Дебют Сокольского" to "b4 e5 Bb2 Bxb4 Bxe5 Nf6"
    )

    /** Встроенные линии с русскими названиями. */
    val builtin: List<Line> by lazy { RAW.map { Line(it.first, it.second.split(' ')) } }

    /** Линии из большой базы (lichess chess-openings), подгружаются при старте приложения. */
    @Volatile private var extra: List<Line> = emptyList()

    val lines: List<Line> get() = builtin + extra

    @Volatile private var map: Map<String, Pair<String, Int>>? = null
    @Volatile private var trainer: List<Line>? = null

    private fun buildMap(src: List<Line>, into: HashMap<String, Pair<String, Int>>) {
        for (line in src) {
            var pos = Position.start()
            for (san in line.sans) {
                val mv = pos.parseSan(san) ?: break
                pos = pos.play(mv)
                val key = pos.key()
                val prev = into[key]
                if (prev == null || line.sans.size < prev.second) into[key] = line.name to line.sans.size
            }
        }
    }

    /** Ключ позиции → название дебюта (русские названия встроенных линий важнее). */
    private val bookMap: Map<String, Pair<String, Int>>
        get() = map ?: synchronized(this) {
            map ?: HashMap<String, Pair<String, Int>>().also { buildMap(builtin, it) }.also { map = it }
        }

    /**
     * Подключает большую базу. cached — готовая карта позиций из кэша (если есть).
     * Возвращает карту позиций базы, чтобы её можно было сохранить в кэш.
     */
    fun install(db: List<Line>, cached: Map<String, Pair<String, Int>>?): Map<String, Pair<String, Int>> {
        val dbMap = HashMap<String, Pair<String, Int>>()
        if (cached != null) dbMap.putAll(cached) else buildMap(db, dbMap)
        val full = HashMap<String, Pair<String, Int>>(dbMap)
        val own = HashMap<String, Pair<String, Int>>()
        buildMap(builtin, own)
        full.putAll(own)
        synchronized(this) {
            extra = db
            map = full
            trainer = null
        }
        return dbMap
    }

    /** Разбирает файл базы lichess (TSV: eco, name, pgn). */
    fun parseTsv(text: String): List<Line> {
        val res = ArrayList<Line>()
        for (row in text.lineSequence()) {
            val cols = row.split('\t')
            if (cols.size < 3 || cols[0] == "eco") continue
            val sans = cols[2].trim().split(Regex("\\s+")).filter { it.isNotEmpty() && !it.matches(Regex("\\d+\\.+")) }
            if (sans.isEmpty()) continue
            res.add(Line(OpeningNames.ru(cols[1].trim()), sans))
        }
        return res
    }

    fun isBook(p: Position) = bookMap.containsKey(p.key())
    fun nameOf(p: Position): String? = bookMap[p.key()]?.first

    /** Название дебюта по самой глубокой книжной позиции партии. */
    fun detect(positions: List<Position>): String? {
        var name: String? = null
        for (p in positions.drop(1).take(40)) {
            val n = nameOf(p) ?: continue
            name = n
        }
        return name
    }

    /** Линии для тренажёра: сначала встроенные, потом из базы (без коротких). */
    fun trainerLines(): List<Line> = trainer ?: synchronized(this) {
        trainer ?: (builtin.filter { it.sans.size >= 6 } + extra.filter { it.sans.size >= 6 }).also { trainer = it }
    }

    /** Ходы, которые книга знает в данной позиции (для тренажёра). */
    fun bookReplies(p: Position): List<Move> {
        val res = LinkedHashSet<Move>()
        for (m in p.legalMoves()) if (isBook(p.play(m))) res.add(m)
        return res.toList()
    }
}
