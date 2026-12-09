package ua.kpi.expenses.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ua.kpi.expenses.security.CurrentUser;

/**
 * JSON-RPC 2.0 endpoint: {@code POST /rpc}. Authentication is the same Bearer token as for REST.
 * Errors are reported inside the JSON-RPC response (HTTP 200); a request that consists only of
 * notifications gets 204 No Content.
 */
@RestController
public class JsonRpcController {

    private final JsonRpcDispatcher dispatcher;

    /**
     * Creates the controller.
     *
     * @param dispatcher JSON-RPC engine
     */
    public JsonRpcController(JsonRpcDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * POST /rpc.
     *
     * @param body  raw request text (single request or batch)
     * @param actor authenticated caller
     * @return JSON-RPC response, or 204 when there is nothing to return
     */
    @PostMapping(value = "/rpc", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JsonNode> rpc(@RequestBody(required = false) String body,
                                        @AuthenticationPrincipal CurrentUser actor) {
        JsonNode response = dispatcher.handle(body, actor);
        if (response == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(response);
    }
}
