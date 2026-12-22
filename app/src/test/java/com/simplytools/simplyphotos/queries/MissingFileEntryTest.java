package com.simplytools.simplyphotos.queries;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

/**
 * Bug: the gallery listed a screenshot that is not on the phone (MediaStore still had the entry)
 * and "reload database" copied it again.
 */
public class MissingFileEntryTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void deletedFileIsMissing() throws IOException {
        File file = folder.newFile("shot.jpg");
        assertFalse(MediaDBRepository.Impl.isMissingFile(file.getPath()));
        assertTrue(file.delete());
        assertTrue(MediaDBRepository.Impl.isMissingFile(file.getPath()));
    }

    @Test
    public void entriesWithoutPathAreNotJudged() {
        assertFalse(MediaDBRepository.Impl.isMissingFile(null));
        assertFalse(MediaDBRepository.Impl.isMissingFile(""));
    }
}
