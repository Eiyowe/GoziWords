package com.goziwords.nativeapp

import androidx.compose.runtime.Immutable

@Immutable
data class WordOccurrence(
    val paperId: String,
    val paperLevel: Int,
    val paperYear: Int,
    val paperSession: String,
    val paperSet: Int,
    val sectionType: String,
    val passageIndex: Int,
    val paragraphKey: String?,
    val matchedToken: String,
    val snippet: String
)

@Immutable
data class ReadingJumpTarget(
    val paper: ReadingPaper,
    val sectionType: String,
    val passageIndex: Int = 0,
    val paragraphKey: String? = null,
    val highlightWordBase: String
)

class PaperWordIndex(
    val wordToOccurrences: Map<String, List<WordOccurrence>>,
    val paperCoreWords: Map<String, List<WordItem>>
) {
    fun prioritizedOccurrences(word: WordItem, deck: String): List<WordOccurrence> {
        val list = wordToOccurrences[word.w.lowercase()] ?: return emptyList()
        val preferredLevel = when (deck) {
            "4" -> 4
            "6" -> 6
            else -> null
        }
        return list.sortedWith(
            compareBy<WordOccurrence> { occ ->
                if (preferredLevel == null || occ.paperLevel == preferredLevel) 0 else 1
            }
                .thenByDescending { it.paperYear }
                .thenByDescending { it.paperSession.toIntOrNull() ?: 0 }
                .thenBy { it.paperSet }
        )
    }
}

private val BASIC_STOP_WORDS: Set<String> = hashSetOf(
    "the", "and", "for", "that", "with", "this", "from", "they", "have", "were", "been", "being",
    "which", "their", "there", "these", "those", "about", "would", "could", "should", "will",
    "into", "than", "then", "them", "some", "more", "most", "much", "many", "such", "other",
    "only", "also", "very", "just", "over", "after", "before", "under", "between", "through",
    "during", "while", "where", "when", "what", "who", "whom", "whose", "why", "how", "because",
    "since", "until", "although", "though", "unless", "whether", "both", "each", "every", "all",
    "any", "few", "little", "own", "same", "well", "even", "still", "back", "down", "here",
    "make", "made", "take", "took", "taken", "give", "gave", "given", "come", "came", "know",
    "knew", "known", "think", "thought", "look", "want", "need", "like", "time", "year", "years",
    "people", "person", "thing", "things", "good", "great", "new", "old", "high", "long", "big",
    "small", "large", "first", "last", "next", "work", "used", "using", "find", "found", "part",
    "place", "live", "life", "week", "days", "away", "near", "keep", "kept", "turn", "show",
    "help", "tell", "told", "call", "called", "feel", "felt", "seem", "seemed", "become",
    "became", "mean", "meant", "leave", "left", "might", "must", "shall", "without", "within",
    "along", "across", "among", "around", "behind", "beyond", "against", "toward", "towards",
    "above", "below", "another", "often", "always", "never", "sometimes", "however", "therefore",
    "yet", "too", "off", "out", "now", "way", "ways", "does", "did", "done", "had", "has", "was",
    "are", "can", "may", "not", "but", "one", "two", "three", "four", "five", "said", "says",
    "get", "got", "see", "saw", "seen", "goes", "went", "gone", "put", "let", "run", "set",
    "man", "men", "woman", "women", "child", "children", "world", "country", "state", "home",
    "school", "water", "money", "night", "today", "study", "number", "group", "family", "hand",
    "hands", "head", "eyes", "face", "room", "door", "name", "word", "words", "book", "books",
    "story", "paper", "fact", "idea", "kind", "area", "line", "side", "point", "case", "week"
)

fun isWordTokenChar(ch: Char): Boolean = ch.isLetter() || ch == '\'' || ch == '-'

inline fun scanAsciiTokens(text: String, onToken: (start: Int, endExclusive: Int, token: String) -> Unit) {
    val n = text.length
    var i = 0
    while (i < n) {
        while (i < n && !text[i].isLetter()) i++
        if (i >= n) break
        val start = i
        i++
        while (i < n && isWordTokenChar(text[i])) i++
        var end = i
        while (end > start && !text[end - 1].isLetter()) end--
        if (end > start) {
            onToken(start, end, text.substring(start, end))
        }
    }
}

fun tokenMatchesBaseWord(
    token: String,
    baseLower: String,
    wordIndex: Map<String, WordItem>,
    repo: GoziRepository
): Boolean {
    if (token.isEmpty() || baseLower.isEmpty()) return false
    val tl = token.lowercase()
    if (tl == baseLower) return true
    if (tl.length >= 2 && baseLower.length >= 2 && tl[0] == baseLower[0]) {
        val found = repo.lookupWord(wordIndex, tl)
        if (found != null && found.w.equals(baseLower, ignoreCase = true)) return true
    }
    return false
}

private fun makeSnippet(text: String, start: Int, end: Int): String {
    val cleanStart = (start - 26).coerceAtLeast(0)
    val cleanEnd = (end + 42).coerceAtMost(text.length)
    val raw = text.substring(cleanStart, cleanEnd).replace('\n', ' ').trim()
    val prefix = if (cleanStart > 0) "…" else ""
    val suffix = if (cleanEnd < text.length) "…" else ""
    return prefix + raw + suffix
}

private fun sectionPriority(secType: String): Int = when (secType) {
    "mcq" -> 3
    "matching" -> 2
    else -> 1
}

fun buildPaperWordIndex(
    words: List<WordItem>,
    wordIndex: Map<String, WordItem>,
    papers: List<ReadingPaper>,
    repo: GoziRepository
): PaperWordIndex {
    val occByWordAndPaper = HashMap<String, LinkedHashMap<String, WordOccurrence>>(words.size)
    val coreMap = HashMap<String, List<WordItem>>(papers.size)

    for (paper in papers) {
        val perPaperBestOcc = HashMap<String, WordOccurrence>(256)
        val perPaperScores = HashMap<String, Int>(256)
        val perPaperWordItems = HashMap<String, WordItem>(256)
        val bankBases = HashSet<String>(24)

        fun recordText(
            text: String,
            secType: String,
            passageIdx: Int,
            paraKey: String?,
            weight: Int,
            isBank: Boolean = false
        ) {
            if (text.isBlank()) return
            scanAsciiTokens(text) { start, end, token ->
                val item = repo.lookupWord(wordIndex, token) ?: return@scanAsciiTokens
                val base = item.w.lowercase()
                if (isBank) bankBases.add(base)

                perPaperWordItems[base] = item
                val prevScore = perPaperScores[base] ?: 0
                perPaperScores[base] = prevScore + weight

                val existing = perPaperBestOcc[base]
                val shouldReplace = existing == null ||
                    sectionPriority(secType) > sectionPriority(existing.sectionType) ||
                    (sectionPriority(secType) == sectionPriority(existing.sectionType) &&
                        token.equals(base, ignoreCase = true) && !existing.matchedToken.equals(base, ignoreCase = true))
                if (shouldReplace) {
                    perPaperBestOcc[base] = WordOccurrence(
                        paperId = paper.id,
                        paperLevel = paper.level,
                        paperYear = paper.year,
                        paperSession = paper.session,
                        paperSet = paper.set,
                        sectionType = secType,
                        passageIndex = passageIdx,
                        paragraphKey = paraKey,
                        matchedToken = token,
                        snippet = makeSnippet(text, start, end)
                    )
                }
            }
        }

        for (sec in paper.sections) {
            when (sec.type) {
                "cloze" -> {
                    sec.wordBank?.forEach { wb ->
                        recordText(wb.word, "cloze", 0, null, weight = 12, isBank = true)
                    }
                    sec.passage?.let { p ->
                        recordText(p, "cloze", 0, null, weight = 3)
                    }
                }
                "matching" -> {
                    sec.passageTitle?.let { t ->
                        recordText(t, "matching", 0, sec.paragraphs?.firstOrNull()?.key, weight = 4)
                    }
                    sec.paragraphs?.forEach { para ->
                        recordText(para.text, "matching", 0, para.key, weight = 3)
                    }
                    sec.questions?.forEach { q ->
                        recordText(q.text, "matching", 0, q.answer.ifBlank { null }, weight = 4)
                    }
                }
                else -> {
                    sec.passages?.forEachIndexed { pi, psg ->
                        recordText(psg.passage, "mcq", pi, null, weight = 3)
                        psg.questions.forEach { q ->
                            recordText(q.text, "mcq", pi, null, weight = 4)
                            q.options.forEach { opt ->
                                recordText(opt.text, "mcq", pi, null, weight = 3)
                            }
                        }
                    }
                }
            }
        }

        for ((base, occ) in perPaperBestOcc) {
            val map = occByWordAndPaper.getOrPut(base) { LinkedHashMap() }
            map[paper.id] = occ
        }

        val rankedCore = perPaperWordItems.entries
            .asSequence()
            .filter { (base, item) ->
                val inBank = bankBases.contains(base)
                inBank || (!BASIC_STOP_WORDS.contains(base) && (base.length >= 4 || item.lv == 6))
            }
            .sortedWith(
                compareByDescending<Map.Entry<String, WordItem>> { (base, item) ->
                    val freqScore = (perPaperScores[base] ?: 0).coerceAtMost(18)
                    val bankBonus = if (bankBases.contains(base)) 24 else 0
                    val levelBonus = if (item.lv == 6) 6 else 0
                    val lenBonus = if (base.length >= 7) 3 else 0
                    bankBonus + freqScore + levelBonus + lenBonus
                }.thenBy { it.key }
            )
            .take(80)
            .map { it.value }
            .toList()

        coreMap[paper.id] = rankedCore
    }

    val sortedWordMap = HashMap<String, List<WordOccurrence>>(occByWordAndPaper.size)
    for ((base, paperMap) in occByWordAndPaper) {
        sortedWordMap[base] = paperMap.values.sortedWith(
            compareByDescending<WordOccurrence> { it.paperYear }
                .thenByDescending { it.paperSession.toIntOrNull() ?: 0 }
                .thenBy { it.paperSet }
        )
    }

    return PaperWordIndex(
        wordToOccurrences = sortedWordMap,
        paperCoreWords = coreMap
    )
}
