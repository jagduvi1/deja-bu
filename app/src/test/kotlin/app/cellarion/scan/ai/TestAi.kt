package app.cellarion.scan.ai

import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Secret
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineType
import app.cellarion.addon.fake.MemoryStore
import app.cellarion.ai.AboutWine
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiSettings
import app.cellarion.ai.AiUse
import app.cellarion.ai.LabelAi
import app.cellarion.ai.LabelFacts
import app.cellarion.ai.Provider
import app.cellarion.ai.Source
import kotlin.time.Duration
import kotlinx.coroutines.delay

/** An AI that says what a test wants, and remembers what it was asked. */
class TestAi : LabelAi {
    val settings = MemoryStore<AiSettings>()
    val count = MemoryStore<AiCount>()
    var month = "2026-12"

    /** The settings it was opened with, in order. */
    val opened = mutableListOf<AiSettings>()
    val parts = AiParts(
        settings, count, open = { this.also { _ -> opened += it } }, testLabel = { TEST_LABEL }, month = { month },
    )

    var reads: AiReply<LabelFacts> = AiReply.Ok(SILVANER, READING)
    var finds: AiReply<AboutWine> = AiReply.Ok(ON_THE_WEB, SEARCHING)
    var offers: AiReply<List<String>> = AiReply.Ok(listOf("claude-haiku-5-5", "claude-opus-5-6"))
    var answersAfter = Duration.ZERO

    val photos = mutableListOf<LabelPhoto>()
    val searches = mutableListOf<LabelFacts>()

    /** The member has given the app a key before. */
    fun isOn(searchesWeb: Boolean = false, provider: Provider = Provider.CLAUDE) = apply {
        settings.value = AiSettings(
            provider, KEY, provider.recommended, "https://192.168.1.10/v1/".takeIf { provider == Provider.OWN }, searchesWeb,
        )
    }

    override suspend fun read(photo: LabelPhoto): AiReply<LabelFacts> {
        photos += photo
        delay(answersAfter)
        return if (photo === TEST_LABEL && reads is AiReply.Ok && !readsTestLabelWrong) AiReply.Ok(TEST_FACTS) else reads
    }

    var readsTestLabelWrong = false

    override suspend fun search(wine: LabelFacts): AiReply<AboutWine> {
        searches += wine
        delay(answersAfter)
        return finds
    }

    override suspend fun models(): AiReply<List<String>> = offers

    companion object {
        val KEY = Secret("sk-test-0000-7Q2a")
        val TEST_LABEL = LabelPhoto(byteArrayOf(1))
        val TEST_FACTS = LabelFacts(
            "Barolo", "Cantina Esempio", "Italy", "Piedmont", "Barolo", Vintage.Year(2019), WineType.RED, emptyList(), null,
        )

        val READING = AiUse(2_804, dollars = 0.00043, isFromPriceList = true)
        val SEARCHING = AiUse(18_350, searches = 2, dollars = 0.022, isFromPriceList = true)

        /** Cellarion does not know it. */
        val SILVANER = LabelFacts(
            "Silvaner", "Weingut Niemand", "Germany", "Franken", null, Vintage.Year(2021), WineType.WHITE,
            listOf("Silvaner"), "Dry, with green apple. It goes with asparagus.",
        )
        val ON_THE_WEB = AboutWine(
            "Weingut Niemand is a small estate in Franken. Its Silvaner is dry and grows on shell limestone.",
            listOf(Source("Weingut Niemand, Franken", "https://niemand.example/silvaner")),
        )
    }
}
