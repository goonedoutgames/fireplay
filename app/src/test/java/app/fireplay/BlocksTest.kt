package app.fireplay

import app.fireplay.api.Gif
import app.fireplay.data.Blocks
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocksTest {
    private val gif = Gif(id = "abc", userName = "SomeOne", tags = listOf("Blonde", "Outdoor"))

    @Test fun nothingBlockedHidesNothing() = assertFalse(Blocks().hides(gif))

    @Test fun blockedTagHidesIgnoringCase() = assertTrue(Blocks(tags = listOf("blonde")).hides(gif))

    @Test fun blockedCreatorHidesIgnoringCase() = assertTrue(Blocks(creators = listOf("someone")).hides(gif))

    @Test fun onlyWholeTagsMatch() = assertFalse(Blocks(tags = listOf("blond", "door")).hides(gif))

    @Test fun creatorNamesAreNotTags() = assertFalse(Blocks(tags = listOf("someone"), creators = listOf("blonde")).hides(gif))
}
