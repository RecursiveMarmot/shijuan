package com.recursivemarmot.shijuan

private val classics = listOf(
    Hit("红楼梦 · 紅樓夢","中文 · 曹雪芹 · Gutenberg","https://www.gutenberg.org/ebooks/24264.epub3.images","EPUB"),
    Hit("三国演义 · 三國志演義","中文 · 罗贯中 · Gutenberg","https://www.gutenberg.org/ebooks/23950.epub3.images","EPUB"),
    Hit("水浒传 · 水滸傳","中文 · 施耐庵 · Gutenberg","https://www.gutenberg.org/ebooks/23863.epub3.images","EPUB"),
    Hit("西游记 · 西遊記","中文 · 吴承恩 · Gutenberg","https://www.gutenberg.org/ebooks/23962.epub3.images","EPUB"),
    Hit("唐诗三百首 · 唐詩三百首","中文 · 蘅塘退士 · Gutenberg","https://www.gutenberg.org/ebooks/52323.epub3.images","EPUB"),
    Hit("傲慢与偏见 · Pride and Prejudice","英文 · 简·奥斯汀 Jane Austen · Gutenberg","https://www.gutenberg.org/ebooks/1342.epub3.images","EPUB"),
    Hit("简爱 · Jane Eyre","英文 · 夏洛蒂·勃朗特 Charlotte Brontë · Gutenberg","https://www.gutenberg.org/ebooks/1260.epub3.images","EPUB"),
    Hit("呼啸山庄 · Wuthering Heights","英文 · 艾米莉·勃朗特 Emily Brontë · Gutenberg","https://www.gutenberg.org/ebooks/768.epub3.images","EPUB"),
    Hit("双城记 · A Tale of Two Cities","英文 · 狄更斯 Charles Dickens · Gutenberg","https://www.gutenberg.org/ebooks/98.epub3.images","EPUB"),
    Hit("白鲸 · Moby Dick","英文 · 梅尔维尔 Herman Melville · Gutenberg","https://www.gutenberg.org/ebooks/2701.epub3.images","EPUB"),
    Hit("弗兰肯斯坦 · Frankenstein","英文 · 玛丽·雪莱 Mary Shelley · Gutenberg","https://www.gutenberg.org/ebooks/84.epub3.images","EPUB"),
    Hit("爱丽丝梦游仙境 · Alice's Adventures in Wonderland","英文 · 刘易斯·卡罗尔 Lewis Carroll · Gutenberg","https://www.gutenberg.org/ebooks/11.epub3.images","EPUB"),
    Hit("福尔摩斯探案集 · The Adventures of Sherlock Holmes","英文 · 柯南·道尔 Arthur Conan Doyle · Gutenberg","https://www.gutenberg.org/ebooks/1661.epub3.images","EPUB"),
    Hit("基督山伯爵 · The Count of Monte Cristo","英文 · 大仲马 Alexandre Dumas · Gutenberg","https://www.gutenberg.org/ebooks/1184.epub3.images","EPUB"),
    Hit("远大前程 · Great Expectations","英文 · 狄更斯 Charles Dickens · Gutenberg","https://www.gutenberg.org/ebooks/1400.epub3.images","EPUB")
)

private fun normalized(value:String) = value.lowercase().filter { it.isLetterOrDigit() }
fun literature(query:String):List<Hit> {
    val q=normalized(query)
    return classics.filter { q in normalized(it.title) || q in normalized(it.info) }
}
fun translatedTitle(query:String):String {
    val hit=classics.firstOrNull { normalized(it.title.substringBefore(" · ")) == normalized(query) }
    return hit?.title?.substringAfter(" · ") ?: query
}
