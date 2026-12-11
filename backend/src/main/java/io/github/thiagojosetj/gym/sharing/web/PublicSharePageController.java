package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.shared.domain.DomainException;
import io.github.thiagojosetj.gym.shared.web.PublicLocaleResolver;
import io.github.thiagojosetj.gym.sharing.application.SharingService;
import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import io.github.thiagojosetj.gym.sharing.domain.SharingErrorCode;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

import java.util.List;

/**
 * Serves a lightweight, XSS-hardened HTML landing page at {@code /s/{code}} so shared links
 * opened in browsers guide users straight to {@code flowgym://share/{code}} or manual import.
 */
@RestController
@Hidden
public class PublicSharePageController {

    private static final MediaType TEXT_HTML_UTF8 = MediaType.parseMediaType("text/html;charset=UTF-8");
    private static final String CSP_POLICY =
            "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";

    private final SharingService sharingService;

    public PublicSharePageController(SharingService sharingService) {
        this.sharingService = sharingService;
    }

    @GetMapping(path = "/s/{code}", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> shareLandingPage(
            @PathVariable("code") String code,
            HttpServletRequest request) {
        ResolvedShareResponse resolved = sharingService.resolveShare(code);
        boolean english = PublicLocaleResolver.prefersEnglish(request);
        String html = buildShareHtml(resolved, english);
        return htmlResponse(HttpStatus.OK, html);
    }

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<String> handleDomainError(DomainException ex, HttpServletRequest request) {
        HttpStatus status = ex.status();
        boolean english = PublicLocaleResolver.prefersEnglish(request);
        String heading;
        String message;
        if (SharingErrorCode.SHARE_REVOKED.equals(ex.code())) {
            status = HttpStatus.GONE;
            heading = english ? "Link revoked" : "Link revogado";
            message = english
                    ? "This share link was revoked by its author."
                    : "Este link de compartilhamento foi revogado pelo autor.";
        } else if (SharingErrorCode.SHARE_EXPIRED.equals(ex.code())) {
            status = HttpStatus.GONE;
            heading = english ? "Link expired" : "Link expirado";
            message = english
                    ? "This share link has reached its expiration date."
                    : "Este link de compartilhamento atingiu o prazo de validade.";
        } else {
            status = status.is4xxClientError() ? status : HttpStatus.NOT_FOUND;
            heading = english ? "Link not found" : "Link não encontrado";
            message = english
                    ? "No shared workout or routine was found for this code."
                    : "Não encontramos nenhum treino ou rotina compartilhada com este código.";
        }
        return htmlResponse(status, buildErrorHtml(heading, message, english));
    }

    private static ResponseEntity<String> htmlResponse(HttpStatus status, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(TEXT_HTML_UTF8);
        headers.set("Content-Security-Policy", CSP_POLICY);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        headers.setCacheControl("no-store");
        headers.setVary(List.of(HttpHeaders.ACCEPT_LANGUAGE));
        return new ResponseEntity<>(body, headers, status);
    }

    private static String buildShareHtml(ResolvedShareResponse resolved, boolean english) {
        String htmlLang = english ? "en" : "pt-BR";
        String kindLabel = resolved.kind() == ShareKind.ROUTINE
                ? (english ? "Shared routine" : "Rotina compartilhada")
                : (english ? "Shared workout" : "Treino compartilhado");
        String codeLabel = english ? "Manual import code" : "Código para importação manual";
        String openButtonLabel = english ? "Open in FlowGym" : "Abrir no FlowGym";
        String fallbackNoteHtml = english
                ? "If the app does not open automatically, open FlowGym, tap <strong>Workouts → Import</strong> (or <strong>Routines → Import</strong>) and enter the code above."
                : "Se o app não abrir automaticamente, abra o FlowGym, toque em <strong>Treinos → Importar</strong> (ou <strong>Rotinas → Importar</strong>) e informe o código acima.";
        String escapedTitle = HtmlUtils.htmlEscape(resolved.title());
        String rawCode = resolved.code();
        String formattedCode = formatCode(rawCode);
        String escapedCode = HtmlUtils.htmlEscape(formattedCode);
        String escapedDeepLink = HtmlUtils.htmlEscape("flowgym://share/" + rawCode);
        String summaryLine = HtmlUtils.htmlEscape(buildSummaryLine(resolved, english));
        String privacyLine = HtmlUtils.htmlEscape(buildPrivacyLine(resolved, english));

        return """
                <!DOCTYPE html>
                <html lang="%s">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>%s — FlowGym</title>
                  <style>
                    body { font-family: system-ui, -apple-system, sans-serif; background: #f5f7f6; color: #191c1b; margin: 0; padding: 24px; }
                    main { max-width: 520px; margin: 24px auto; background: #ffffff; border-radius: 16px; padding: 24px; box-shadow: 0 2px 12px rgba(0,0,0,0.08); }
                    .badge { display: inline-block; font-size: 12px; font-weight: 600; color: #006b5f; background: #e0f2ef; padding: 4px 10px; border-radius: 999px; }
                    h1 { font-size: 24px; margin: 12px 0 8px; word-break: break-word; }
                    p { line-height: 1.5; color: #3f4946; margin: 8px 0; }
                    .code-box { margin: 16px 0; padding: 14px; background: #f0f4f3; border-radius: 12px; text-align: center; }
                    .code-label { display: block; font-size: 12px; color: #52605d; margin-bottom: 4px; }
                    .code-value { font-family: ui-monospace, monospace; font-size: 24px; font-weight: 700; letter-spacing: 2px; color: #191c1b; }
                    .btn { display: block; text-align: center; background: #006b5f; color: #ffffff; text-decoration: none; font-weight: 600; padding: 14px 18px; border-radius: 12px; margin-top: 16px; }
                    .note { font-size: 13px; color: #52605d; margin-top: 16px; }
                  </style>
                </head>
                <body>
                  <main>
                    <span class="badge">%s</span>
                    <h1>%s</h1>
                    <p>%s</p>
                    <div class="code-box">
                      <span class="code-label">%s</span>
                      <span class="code-value">%s</span>
                    </div>
                    <a class="btn" href="%s">%s</a>
                    <p class="note">%s</p>
                    <p class="note">%s</p>
                  </main>
                </body>
                </html>
                """.formatted(
                htmlLang,
                escapedTitle,
                HtmlUtils.htmlEscape(kindLabel),
                escapedTitle,
                summaryLine,
                HtmlUtils.htmlEscape(codeLabel),
                escapedCode,
                escapedDeepLink,
                HtmlUtils.htmlEscape(openButtonLabel),
                privacyLine,
                fallbackNoteHtml);
    }

    private static String buildErrorHtml(String heading, String message, boolean english) {
        String htmlLang = english ? "en" : "pt-BR";
        String escapedHeading = HtmlUtils.htmlEscape(heading);
        String escapedMessage = HtmlUtils.htmlEscape(message);
        return """
                <!DOCTYPE html>
                <html lang="%s">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>%s — FlowGym</title>
                  <style>
                    body { font-family: system-ui, -apple-system, sans-serif; background: #f5f7f6; color: #191c1b; margin: 0; padding: 24px; }
                    main { max-width: 520px; margin: 24px auto; background: #ffffff; border-radius: 16px; padding: 24px; box-shadow: 0 2px 12px rgba(0,0,0,0.08); }
                    h1 { font-size: 22px; margin: 0 0 8px; }
                    p { line-height: 1.5; color: #3f4946; margin: 8px 0; }
                  </style>
                </head>
                <body>
                  <main>
                    <h1>%s</h1>
                    <p>%s</p>
                  </main>
                </body>
                </html>
                """.formatted(htmlLang, escapedHeading, escapedHeading, escapedMessage);
    }

    private static String buildSummaryLine(ResolvedShareResponse resolved, boolean english) {
        if (resolved.kind() == ShareKind.ROUTINE && resolved.routine() != null) {
            SharedRoutineDto routine = resolved.routine();
            int totalDays = routine.slots().size();
            long workoutDays = routine.slots().stream()
                    .filter(s -> s.templateIndex() != null)
                    .count();
            if (english) {
                String mode = "WEEKLY".equals(routine.kind()) ? "Fixed weekly" : "Cycle";
                String workoutWord = workoutDays == 1 ? "workout" : "workouts";
                String dayWord = totalDays == 1 ? "day" : "days";
                return mode + " · " + workoutDays + " " + workoutWord + " across " + totalDays + " " + dayWord + ".";
            }
            String mode = "WEEKLY".equals(routine.kind()) ? "Semanal fixa" : "Ciclo";
            return mode + " · " + workoutDays + " treino(s) em " + totalDays + " dia(s).";
        }
        if (resolved.template() != null) {
            SharedTemplateDto template = resolved.template();
            int exercises = template.exercises().size();
            int sets = template.exercises().stream()
                    .mapToInt(e -> e.sets().size())
                    .sum();
            if (english) {
                String exerciseWord = exercises == 1 ? "exercise" : "exercises";
                String setWord = sets == 1 ? "planned set" : "planned sets";
                return exercises + " " + exerciseWord + " · " + sets + " " + setWord + ".";
            }
            return exercises + " exercício(s) · " + sets + " série(s) planejada(s).";
        }
        return english
                ? "Structure ready to import as an independent copy."
                : "Estrutura pronta para importação como cópia independente.";
    }

    private static String buildPrivacyLine(ResolvedShareResponse resolved, boolean english) {
        if (english) {
            return "Planned loads: "
                    + (resolved.includePlannedWeights() ? "included" : "not included")
                    + " · Notes: "
                    + (resolved.includeNotes() ? "included" : "not included")
                    + ". Session history, personal records, and body measurements are never included.";
        }
        return "Cargas planejadas: "
                + (resolved.includePlannedWeights() ? "incluídas" : "não incluídas")
                + " · Observações: "
                + (resolved.includeNotes() ? "incluídas" : "não incluídas")
                + ". Histórico de sessões, recordes e dados corporais nunca são incluídos.";
    }

    private static String formatCode(String rawCode) {
        if (rawCode != null && rawCode.length() == 8) {
            return rawCode.substring(0, 4) + "-" + rawCode.substring(4);
        }
        return rawCode == null ? "" : rawCode;
    }
}
