package app.cellarion.scan.find

import kotlin.test.Test
import kotlin.test.assertEquals

class LinesToTapTest {
    @Test
    fun `a line that comes again with a letter or two misread is there once, as it came first`() {
        val twice = listOf(
            "COTEAUX DE L", "COTEAUX DE I", "Ncolas EXEMPLE &Frm", "FRANKEN", "Nicolas EXEMPLE&Fr", "CÔTE-RÔTIE",
            "COTE - ROTIE", "franken.", "BAROLO", "BAROL0",
        )
        val once = listOf("COTEAUX DE L", "Ncolas EXEMPLE &Frm", "FRANKEN", "CÔTE-RÔTIE", "BAROLO")
        assertEquals(once, linesToTap(twice))
    }

    @Test
    fun `lines that only look alike are all there`() {
        val different = listOf(
            "Barolo", "Barbera", "Barolo Cannubi", "Pinot Noir", "Pinot Nero", "Rosso", "Rosé", "Grand Cru",
            "Grand Vin", "Gevrey-Chambertin Premier Cru", "Gevrey-Chambertin Premier Cru Modele",
        )
        assertEquals(different, linesToTap(different))
    }

    @Test
    fun `a year is no name, so it cannot be tapped`() {
        assertEquals(listOf("Silvaner", "14% vol"), linesToTap(listOf("Silvaner", "2021", "14% vol", "0,75")))
    }
}
