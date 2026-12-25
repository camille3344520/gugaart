package com.gugugaga.app.discover








class CatalogShelf(val id: String, val title: String, val works: List<DiscoverWork>, val heading: String = title)

private fun w(key: String, kind: DiscoverKind, title: String, year: Int, rating: Double, overview: String) =
    DiscoverWork(key = "catalog:${kind.id}:$key", kind = kind, title = title, year = year, rating = rating, overview = overview)


private val CLASSIC_TV: List<DiscoverWork> = listOf(
    w("zhiming", DiscoverKind.Tv, "漫长的季节", 2023, 9.4, "故事横跨三个时空，讲述东北小城里一桩悬案的来龙去脉。"),
    w("sanmei", DiscoverKind.Tv, "三体", 2023, 8.7, "物理学教授汪淼与刑警史强，一起调查科学家接连自杀背后的真相。"),
    w("kuangbiao", DiscoverKind.Tv, "狂飙", 2023, 8.5, "一名刑警与一名黑势力头目之间长达二十年的正邪较量。"),
    w("fanhua", DiscoverKind.Tv, "繁花", 2023, 8.3, "九十年代的上海，黄河路上的一段商海沉浮与人间烟火。"),
    w("chenmo", DiscoverKind.Tv, "沉默的真相", 2020, 9.1, "一个地铁站的离奇抛尸案，牵出七年前一桩被掩埋的旧案。"),
    w("daming", DiscoverKind.Tv, "大明王朝1566", 2007, 9.7, "嘉靖年间，一位孤臣与整个朝局之间的博弈与挣扎。"),
    w("renmin", DiscoverKind.Tv, "人民的名义", 2017, 8.3, "一场围绕反腐展开的多方博弈，揭示官场生态的另一面。"),
    w("tongzhuo", DiscoverKind.Tv, "隐秘的角落", 2020, 8.8, "三个孩子无意间拍下一段影像，从此生活彻底改变。"),
    w("juedai", DiscoverKind.Tv, "绝命毒师", 2008, 9.6, "一位高中化学老师在绝境里走上制毒之路，越陷越深。"),
    w("quanli", DiscoverKind.Tv, "权力的游戏", 2011, 9.3, "七大王国家族为了铁王座彼此倾轧，凛冬将至。"),
)


private val CLASSIC_MOVIE: List<DiscoverWork> = listOf(
    w("liulang", DiscoverKind.Movie, "流浪地球", 2019, 7.9, "太阳即将毁灭，人类选择带着地球一起流浪。"),
    w("liulang2", DiscoverKind.Movie, "流浪地球2", 2023, 8.3, "在末日来临之前，人类为延续文明付出的代价与牺牲。"),
    w("manjianghong", DiscoverKind.Movie, "满江红", 2023, 7.0, "南宋绍兴年间，一桩发生在宰相府邸的命案引出惊天布局。"),
    w("nazha", DiscoverKind.Movie, "哪吒之魔童降世", 2019, 8.4, "本应是灵珠转世的哪吒，却成了人人喊打的魔童。"),
    w("babaili", DiscoverKind.Movie, "八佰", 2020, 7.5, "四行仓库里的一群士兵，在绝境中守了四天四夜。"),
    w("shuimen", DiscoverKind.Movie, "我不是药神", 2018, 9.0, "一个只想赚钱的印度神油店老板，最后成了无数人的\"药神\"。"),
    w("fanghua", DiscoverKind.Movie, "芳华", 2017, 7.6, "文工团里的一群年轻人，在时代洪流里被推向了不同的命运。"),
    w("diyu", DiscoverKind.Movie, "无间道", 2002, 9.3, "一个卧底警察和一个卧底黑帮，在彼此的谎言里越走越深。"),
    w("yingxiong", DiscoverKind.Movie, "英雄", 2002, 7.8, "刺客与秦王之间，一场关于\"天下\"与\"个人\"的对话。"),
    w("jidong", DiscoverKind.Movie, "让子弹飞", 2010, 9.0, "土匪、县长与恶霸，在鹅城里上演一场荒诞的博弈。"),
)


val CATALOG: List<CatalogShelf> = listOf(
    CatalogShelf("classicTv", "值得一看的剧集", CLASSIC_TV, heading = "精选推荐 · 剧集"),
    CatalogShelf("classicMovie", "值得一看的电影", CLASSIC_MOVIE, heading = "精选推荐 · 电影"),
)


val CATALOG_WORKS: List<DiscoverWork> = CATALOG.flatMap { it.works }
