/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.field

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SpeechOnlyTest : FunSpec({

    fun each(vararg cases: Pair<String, String>, language: String? = null) = cases.forEach { (heard, spoken) ->
        withClue("\"$heard\" ($language)") { SpeechOnly.of(heard, language) shouldBe spoken }
    }

    fun stays(vararg texts: String, language: String? = null) =
        each(*texts.map { it to it }.toTypedArray(), language = language)

    test("the three lines of issue #505 are no speech at all") {
        each("Ähm\n[Räuspern]\n[Hintergrundmusik]" to "")
    }

    test("what Whisper wrote down for nine seconds of music is no speech") {
        each(
            "* Musik *" to "", "(upbeat music)" to "", "[музыка]" to "", "[Musique]" to "", "[Música]" to "",
            "(música)" to "", "[muzyka]" to "", "♫" to "", "(Gerilim müziği)" to "", "[музика]" to "", "[音楽]" to "",
        )
    }

    test("a sound label goes and the sentences around it close up") {
        each(
            "Ich komme. [Räuspern] Bis gleich." to "Ich komme. Bis gleich.",
            "Ich komme [Räuspern] gleich." to "Ich komme gleich.",
            "[BLANK_AUDIO] See you at five." to "See you at five.",
            "See you at five. (laughs)" to "See you at five.",
            "See you at five. [Applause]." to "See you at five.",
            "Erster Absatz.\n\n[Musik]\n\nZweiter Absatz." to "Erster Absatz.\n\nZweiter Absatz.",
            "Hallo [lacht], wie geht es dir?" to "Hallo, wie geht es dir?",
            "Hallo, [lacht], wie geht es dir?" to "Hallo, wie geht es dir?",
            "Milch\n[Musik]\nBrot" to "Milch\nBrot",
            "今日は[音楽]雨です。" to "今日は雨です。",
            "今日は、[拍手]、雨です。" to "今日は、雨です。",
            "(laughter) (applause)" to "",
            "See you. (laughter) (applause) Bye." to "See you. Bye.",
            "[sanfte Musik im Hintergrund] Hallo." to "Hallo.",
        )
    }

    test("brackets that hold words stay, whatever the words are about") {
        stays(
            "[TODO] Anna anrufen", "array[0] ist leer", "Das Konzert (Musik von Bach) war gut.",
            "Anna (Musik) und Ben (Kunst) kommen.", "Siehe Anhang. (Seite 4)", "2 * 3 * 4", "Das ist *wichtig*.",
            "Die AG [Musikschule] tagt morgen.", "See [music theory].", "[Musik einfügen]", "Hraje [muži].",
            "To [musi być] tak.", "Im Bild: [benzene].", "Musik", "Der Zeuge sagte [unverständlich] und ging.", "Er hat (lacht) alles vergessen.",
        )
    }

    test("hesitations go, with the commas that set them off") {
        each(
            "Ähm, ich komme heute, äh, etwas später." to "Ich komme heute etwas später.",
            "Ich äh komme öhm gleich." to "Ich komme gleich.",
            "Ich komme. Ähm. Bis gleich." to "Ich komme. Bis gleich.",
            "Ich komme gleich, ähm." to "Ich komme gleich.",
            "Kommst du, äh?" to "Kommst du?",
            "Wenn du kommst, äh gehe ich." to "Wenn du kommst, gehe ich.",
            "Ich komme ... ähm ... gleich." to "Ich komme ... gleich.",
            "Ähm, äh, ich komme." to "Ich komme.",
            "Er sagte: „Ähm, ich komme.“" to "Er sagte: „Ich komme.“",
            "Um 5, äh, 6 Uhr." to "Um 5, 6 Uhr.",
            "Ähm .NET ist gut." to ".NET ist gut.",
            "- Milch\n- äh, Brot" to "- Milch\n- Brot",
            "ähm, ich komme" to "ich komme",
            "Euh, je viens demain." to "Je viens demain.",
            "Hmm, das passt." to "Das passt.",
            "Эээ, я сегодня, эм, приду позже. Ээээ, примерно в пять." to "Я сегодня приду позже. Примерно в пять.",
            "Э-э, я приду. Э, нет." to "Я приду. Нет.",
            "Приду позже, э, э, примерно в пять." to "Приду позже примерно в пять.",
            "Эээ.\n[кашель]" to "",
        )
    }

    test("the next word takes the capital over unless it is spelled its own way") {
        each(
            "Ähm, wir gehen." to "Wir gehen.", "Ähm, iPhone ist da." to "iPhone ist da.",
            "Ähm, www.example.com geht." to "www.example.com geht.",
        )
    }

    test("what the user has taken over is looked at and not returned") {
        fun rest(head: String, heard: String) = SpeechOnly.of(head + heard, null, head.length)
        rest("Der Gipfel liegt 800 ", "hm höher.") shouldBe "hm höher."
        rest("Kauf bitte", ", ähm, Brot.") shouldBe "Brot."
        rest("Ich komme ", "heute, ähm, später.") shouldBe "heute später."
        rest("Ähm, ich komme. ", "Bis gleich.") shouldBe "Bis gleich."
        rest("Ich komme. ", "Ähm.") shouldBe ""
        rest("Anna ", "(Musik) kommt.") shouldBe "(Musik) kommt."
    }

    test("um goes from English, recognised or chosen") {
        val heard = "Um, so can we, uh, move the meeting to Thursday? Uh, I think, um, that works."
        val spoken = "So can we move the meeting to Thursday? I think that works."
        each(heard to spoken, "\"$heard\"" to "\"$spoken\"")
        each(
            heard to spoken, "So um we meet um tomorrow." to "So we meet tomorrow.", "Um I think so." to "I think so.",
            language = "en",
        )
    }

    test("um stays where it is a word") {
        stays("Um fünf Uhr bin ich da, um zu helfen.", "Um, dois, três.", "Tenho um, talvez dois.")
        stays("Zahlen Sie um, und zwar sofort. That is it.", "Tenho um, e é de Lisboa. I love it.")
        stays("Um fünf Uhr bin ich da.", "Darum, um, und um.", language = "de")
        stays("Um, dois, três, and that is it.", "Imaš dobar um, koristi ga. I vježbaj.")
        stays("Imaš um, koristi. I vježbaj.", "That is it: um fünf Uhr.")
        stays("Um, dois, três, and that is it.", language = "pt")
        stays("Umm Kulthum sang there.", "We saw Umm Qasr.", "She studies at UM.", language = "en")
    }

    test("the Cyrillic ones stay where they are words") {
        stays("Надад хоол, эм, ус хэрэгтэй.", "Тийм ээ.", "Би өнөөдөр, эм, авна.")
        stays("Надад хоол, эм, ус хэрэгтэй.", "Тийм ээ.", language = "mn")
        each("Э, да, эм, приду." to "Да приду.", language = "ru")
    }

    test("what only looks like a hesitation stays") {
        stays(
            "Uh-huh, that works.", "Uh-oh.", "Uh-uh, no.", "Der Gipfel liegt 800 hm höher.", "Das Kabel ist 5 mm dick.",
            "Mhm, genau.", "Das Heu ist trocken.", "Ein Uhu ruft.", "Schreib an info@uh.edu.", "HM Revenue",
            "Er sagte „ähm“ und ging.", "Äh?", "Буква э, которая редкая.", "Eh, genau.", "Ach, oh, ah.",
            "Herr Ehm kommt morgen.", "Frau Öhm ist da.",
            "Guten Tag, Herr Ehm.", "Ich habe Herrn Ehm, den Nachbarn, getroffen.", "Ist das Frau Öhm?", "Es kamen Weber, Ehm, Roth.",
        )
    }

    test("a lone hm is an answer and stays") {
        stays("Hm.", "Hmm")
        each("Ähm." to "")
    }

    test("a text without any of it comes back as it was, spacing included") {
        stays("", "...", " Zwei  Leerzeichen \n", "Erste Zeile\n\n\nZweite Zeile ")
    }
})
