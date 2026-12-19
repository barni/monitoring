package nrw.andresen.monitoring;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import nrw.andresen.monitoring.services.EmailService;
import nrw.andresen.monitoring.services.MonitoringService;
import org.junit.jupiter.api.Test;

/**
 * Die Frist haengt allein an der monotonen Uhr. Die Wanduhr bleibt in diesen
 * Tests unveraendert stehen; frueher haette deshalb keiner der Alarme
 * ausgeloest. Umgekehrt kann ein Sprung der Wanduhr (Zeitumstellung,
 * NTP-Korrektur) die Frist nicht mehr verschieben.
 */
public class MonitoringServiceClockTests {

    private final AtomicLong ticks = new AtomicLong(Long.MAX_VALUE - 5);
    private final EmailService emailService = mock(EmailService.class);
    private final MonitoringService service = new MonitoringService(
            emailService, "test@example.com", 100, 120, Set.of(), ticks::get);

    private void advanceSeconds(long seconds) {
        // Startwert kurz vor dem Ueberlauf: nanoTime darf ueberlaufen, die
        // Differenz muss trotzdem stimmen.
        ticks.addAndGet(TimeUnit.SECONDS.toNanos(seconds));
    }

    @Test
    public void alertIsSentOnceTimeoutHasElapsed() {
        service.monitor("SERVICE-A");

        advanceSeconds(120);
        service.check();
        verify(emailService, never()).sendSimpleMessage(any(), any(), any());

        advanceSeconds(1);
        service.check();
        verify(emailService).sendSimpleMessage(eq("test@example.com"),
                eq("Alarm! System: SERVICE-A"), any());

        // Kein zweiter Alarm fuer denselben Ausfall.
        advanceSeconds(600);
        service.check();
        verify(emailService, times(1)).sendSimpleMessage(any(), contains("Alarm"), any());
    }

    @Test
    public void recoveryIsReportedAfterNextHeartbeat() {
        service.monitor("SERVICE-A");
        advanceSeconds(121);
        service.check();

        service.monitor("SERVICE-A");
        service.check();
        verify(emailService).sendSimpleMessage(eq("test@example.com"),
                eq("Wieder OK! System: SERVICE-A"), any());
    }
}
