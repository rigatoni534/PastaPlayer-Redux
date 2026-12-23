package com.rigatoni534.pastaplayer.music

import kotlin.test.Test
import kotlin.test.assertEquals

class NamesTest {
    private fun d(tag: String, seps: String = ";") = ArtistNames.display(tag, seps)

    @Test fun joinsArtists() {
        assertEquals("Artist One, Artist Two, and Artist Three", d("Artist One; Artist Two; Artist Three"))
        assertEquals("A and B", d("A;B"))
        assertEquals("Solo", d("Solo"))
        assertEquals("A and B", d("A; B; a"))
        assertEquals("A and B", d("A\u0000B"))
        assertEquals("A", d("A;"))
        assertEquals("", d(" "))
    }

    @Test fun keepsNamesWhole() {
        assertEquals("Tyler, The Creator and A\$AP Rocky", d("Tyler, The Creator; A\$AP Rocky", ";,/"))
        assertEquals("AC/DC", d("AC/DC", ";/"))
        assertEquals("Earth, Wind & Fire, Chic, and P!nk", d("Earth, Wind & Fire;Chic;P!nk", ";,/|"))
        assertEquals("Simon &amp; Garfunkel", d("Simon &amp; Garfunkel"))
        assertEquals("Sammy Davis, Jr. and Dean Martin", d("Sammy Davis, Jr., Dean Martin", ","))
        // Only the separators that are on split anything.
        assertEquals("Drake, Future", d("Drake, Future"))
        assertEquals("Drake and Future", d("Drake, Future", ","))
        assertEquals("A and B", d("A / B", "/"))
    }

    @Test fun shortensAlbums() {
        assertEquals(listOf("My Beautiful Dark Twisted Fantasy", "MBDTF"), ShortNames.forAlbum("My Beautiful Dark Twisted Fantasy"))
        assertEquals("GKMC", ShortNames.initials("good kid, m.A.A.d city"))
        assertEquals("TPAB", ShortNames.initials("To Pimp a Butterfly"))
        assertEquals(listOf("Graduation (Deluxe Edition)", "Graduation"), ShortNames.forAlbum("Graduation (Deluxe Edition)"))
        assertEquals("Abbey Road", ShortNames.forAlbum("Abbey Road (2019 Remaster)").last())
        assertEquals(null, ShortNames.initials("Yeezus"))
        assertEquals("ATLWSTD", ShortNames.initials("All the Lights We Saw That Day"))
        assertEquals(null, ShortNames.initials("A Very Long Album Title That Keeps Going and Going"))
    }
}
