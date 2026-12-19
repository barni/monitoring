package nrw.andresen.monitoring;

import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;
import nrw.andresen.monitoring.services.InvalidHeartbeatException;
import nrw.andresen.monitoring.services.MonitoringService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Main rest-controller
 */
@RestController
public class MonitoringController {

    /**
     * Die Adresse stammt bei gesetztem server.forward-headers-strategy mittelbar
     * aus X-Forwarded-For. Vor dem Loggen wird sie deshalb auf das Format einer
     * IP-Adresse geprueft, damit ueber den Header keine Logzeilen gefaelscht
     * werden koennen.
     */
    private static final Pattern SAFE_ADDRESS = Pattern.compile("[0-9a-fA-F:.]{1,45}");

    private final MonitoringService monitoringService;
    private final Logger logger = LoggerFactory.getLogger(MonitoringController.class);

    public MonitoringController(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    /**
     * Rest service receiving an heart beat
     *
     * Der Heartbeat aendert Zustand, ist aber ein GET. Ein Browser, der die
     * Basic-Zugangsdaten fuer die Statusseite gespeichert hat, schickt sie auch
     * mit, wenn eine fremde Webseite diese Adresse einbettet. Browser
     * kennzeichnen die Herkunft einer Anfrage im Header Sec-Fetch-Site.
     * Zugelassen sind nur same-origin (eigene Seite) und none (Adresse direkt
     * eingegeben). Alles andere wird abgewiesen, also cross-site, same-site
     * (andere Subdomain derselben Domain) und unbekannte Werte. Die
     * eigentlichen Heartbeat-Clients (curl, Skripte) senden den Header nicht
     * und sind nicht betroffen.
     *
     * @param name unique identifier
     * @param fetchSite vom Browser gesetzter Header Sec-Fetch-Site, sonst null
     * @return heatbeat object
     */
    @GetMapping("/heartBeat")
    public HeartBeat heartBeat(@RequestParam(value="name") String name,
                               @RequestHeader(value="Sec-Fetch-Site", required=false) String fetchSite,
                               HttpServletRequest request) {
        if (fetchSite != null
                && !"same-origin".equalsIgnoreCase(fetchSite)
                && !"none".equalsIgnoreCase(fetchSite)) {
            logger.warn("Heartbeat von fremder Webseite abgewiesen, Aufrufer: " + clientAddress(request));
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return monitoringService.monitor(name);
    }

    /**
     * Simple rest service returning the actual status of the servicess
     * @return Simple HTML string
     */
    @GetMapping(value = "/status", produces = MediaType.TEXT_HTML_VALUE)
    public String status() {
        return monitoringService.getStatus();
    }

    /**
     * Abgewiesene Heartbeats werden mit 400 beantwortet. Der eigene Ausnahmetyp
     * stellt sicher, dass hier ausschliesslich die im Service bewusst gesetzten
     * Meldungen nach aussen gehen und keine Eingabedaten des Aufrufers.
     */
    @ExceptionHandler(InvalidHeartbeatException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String invalidRequest(InvalidHeartbeatException exception, HttpServletRequest request) {
        logger.warn("Heartbeat abgewiesen: " + exception.getMessage()
                + ", Aufrufer: " + clientAddress(request));
        return exception.getMessage();
    }

    private static String clientAddress(HttpServletRequest request) {
        String address = request.getRemoteAddr();
        if (address == null || !SAFE_ADDRESS.matcher(address).matches()) {
            return "unbekannt";
        }
        return address;
    }
}
