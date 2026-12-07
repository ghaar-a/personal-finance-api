package br.com.tr.personal_finance_api.application.service;

import br.com.tr.personal_finance_api.domain.entity.Note;
import br.com.tr.personal_finance_api.domain.repository.NoteRepository;
import lombok.RequiredArgsConstructor;
import org.owasp.html.PolicyFactory;
import org.owasp.html.Sanitizers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NoteService {

    public static final int MAX_CONTENT_LENGTH = 10_000;

    private static final PolicyFactory POLICY =
            Sanitizers.FORMATTING.and(Sanitizers.LINKS);

    private final NoteRepository noteRepository;

    // Fails closed: content is stored raw only when the mode is explicitly VULNERABLE.
    @Value("${app.security-mode:SECURE}")
    private String securityMode;

    public Note createNote(UUID userId, String content) {

        if (content == null) {
            throw new IllegalArgumentException("Conteúdo não pode ser nulo");
        }

        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException(
                    "Conteúdo deve ter no máximo " + MAX_CONTENT_LENGTH + " caracteres"
            );
        }

        String finalContent = "VULNERABLE".equalsIgnoreCase(securityMode)
                ? content
                : POLICY.sanitize(content);

        Note note = Note.builder()
                .userId(userId)
                .content(finalContent)
                .createdAt(OffsetDateTime.now())
                .build();

        return noteRepository.save(note);
    }

    public List<Note> getUserNotes(UUID userId) {
        return noteRepository.findByUserId(userId);
    }
}