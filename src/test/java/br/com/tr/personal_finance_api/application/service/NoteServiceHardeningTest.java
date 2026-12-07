package br.com.tr.personal_finance_api.application.service;

import br.com.tr.personal_finance_api.domain.entity.Note;
import br.com.tr.personal_finance_api.domain.repository.NoteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NoteServiceHardeningTest {

    private static final String DANGEROUS_CONTENT = "<script>alert(1)</script><b>ok</b>";

    @Mock
    private NoteRepository noteRepository;

    private NoteService noteService;

    @BeforeEach
    void setUp() {
        noteService = new NoteService(noteRepository);
    }

    @Test
    @DisplayName("Modo desconhecido deve sanitizar o conteúdo (falha fechada)")
    void shouldSanitizeWhenSecurityModeIsUnknown() {
        stubSave();
        ReflectionTestUtils.setField(noteService, "securityMode", "SOMETHING_ELSE");

        Note note = noteService.createNote(UUID.randomUUID(), DANGEROUS_CONTENT);

        assertSanitized(note.getContent());
    }

    @Test
    @DisplayName("Modo ausente deve sanitizar o conteúdo (falha fechada)")
    void shouldSanitizeWhenSecurityModeIsMissing() {
        stubSave();
        ReflectionTestUtils.setField(noteService, "securityMode", null);

        Note note = noteService.createNote(UUID.randomUUID(), DANGEROUS_CONTENT);

        assertSanitized(note.getContent());
    }

    @Test
    @DisplayName("Só o modo explicitamente VULNERABLE deve gravar o conteúdo cru")
    void shouldKeepRawContentOnlyWhenModeIsExplicitlyVulnerable() {
        stubSave();
        ReflectionTestUtils.setField(noteService, "securityMode", "vulnerable");

        Note note = noteService.createNote(UUID.randomUUID(), DANGEROUS_CONTENT);

        assertEquals(DANGEROUS_CONTENT, note.getContent());
    }

    @Test
    @DisplayName("Deve rejeitar conteúdo acima do limite sem tocar no banco")
    void shouldRejectContentLongerThanTheLimit() {
        ReflectionTestUtils.setField(noteService, "securityMode", "SECURE");

        String tooLong = "a".repeat(NoteService.MAX_CONTENT_LENGTH + 1);

        assertThrows(
                IllegalArgumentException.class,
                () -> noteService.createNote(UUID.randomUUID(), tooLong)
        );

        verifyNoInteractions(noteRepository);
    }

    @Test
    @DisplayName("Deve aceitar conteúdo exatamente no limite")
    void shouldAcceptContentAtTheLimit() {
        stubSave();
        ReflectionTestUtils.setField(noteService, "securityMode", "SECURE");

        String atTheLimit = "a".repeat(NoteService.MAX_CONTENT_LENGTH);

        Note note = noteService.createNote(UUID.randomUUID(), atTheLimit);

        assertEquals(NoteService.MAX_CONTENT_LENGTH, note.getContent().length());
    }

    private void stubSave() {
        when(noteRepository.save(any(Note.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void assertSanitized(String content) {
        assertFalse(content.contains("<script"));
        assertTrue(content.contains("<b>ok</b>"));
    }
}