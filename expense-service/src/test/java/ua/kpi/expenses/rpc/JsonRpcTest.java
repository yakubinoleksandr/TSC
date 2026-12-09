package ua.kpi.expenses.rpc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import ua.kpi.expenses.AbstractIntegrationTest;
import ua.kpi.expenses.FakeUserService.FakeUser;

/**
 * End-to-end tests of the JSON-RPC 2.0 endpoint (POST /rpc): single calls, batches, notifications and errors.
 */
class JsonRpcTest extends AbstractIntegrationTest {

    private ResultActions rpc(FakeUser user, String body) throws Exception {
        return mockMvc.perform(json(post("/rpc"), user, body));
    }

    private static String call(String method, String params, String id) {
        return "{\"jsonrpc\": \"2.0\", \"method\": \"" + method + "\", \"params\": " + params
                + ", \"id\": " + id + "}";
    }

    private long rpcCreateRecord(FakeUser user, long categoryId, String amount) throws Exception {
        String body = rpc(user, call("create_record",
                "{\"category_id\": " + categoryId + ", \"amount\": " + amount + "}", "1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.result.record_id")).longValue();
    }

    // ---------- single calls

    @Test
    void createRecordReturnsRecordIdAndStatus() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Rpc-create");

        rpc(user, call("create_record", "{\"user_id\": " + user.id() + ", \"category_id\": " + categoryId
                + ", \"amount\": 100.50}", "1"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.jsonrpc").value("2.0"))
                .andExpect(jsonPath("$.result.record_id").isNumber())
                .andExpect(jsonPath("$.result.status").value("created"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void recordLifecycleThroughRpc() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Rpc-lifecycle");
        long recordId = rpcCreateRecord(user, categoryId, "42.25");

        rpc(user, call("get_record", "{\"record_id\": " + recordId + "}", "\"get-1\""))
                .andExpect(jsonPath("$.result.id").value((int) recordId))
                .andExpect(jsonPath("$.result.user_id").value((int) user.id()))
                .andExpect(jsonPath("$.result.amount").value(42.25))
                .andExpect(jsonPath("$.id").value("get-1"));
        rpc(user, call("list_records", "{\"user_id\": " + user.id() + "}", "2"))
                .andExpect(jsonPath("$.result", hasSize(1)));
        rpc(user, call("delete_record", "{\"record_id\": " + recordId + "}", "3"))
                .andExpect(jsonPath("$.result.status").value("deleted"));
        rpc(user, call("get_record", "{\"record_id\": " + recordId + "}", "4"))
                .andExpect(jsonPath("$.error.code").value(-32004));
    }

    @Test
    void categoriesThroughRpc() throws Exception {
        FakeUser user = newUser();

        rpc(user, call("create_category", "{\"name\": \"Rpc personal\"}", "1"))
                .andExpect(jsonPath("$.result.name").value("Rpc personal"))
                .andExpect(jsonPath("$.result.user_id").value((int) user.id()));
        rpc(user, call("list_categories", "{}", "2"))
                .andExpect(jsonPath("$.result[?(@.name == 'Rpc personal')]", hasSize(1)))
                .andExpect(jsonPath("$.result[?(@.name == 'Food')]", hasSize(1)));
    }

    @Test
    void paramsMayBeOmittedWhenNothingIsRequired() throws Exception {
        rpc(newUser(), "{\"jsonrpc\": \"2.0\", \"method\": \"list_categories\", \"id\": 7}")
                .andExpect(jsonPath("$.result").isArray())
                .andExpect(jsonPath("$.id").value(7));
    }

    // ---------- errors

    @Test
    void invalidJsonGivesParseError() throws Exception {
        rpc(newUser(), "{\"jsonrpc\": \"2.0\", \"method\": \"foobar, \"params\": \"bar\", \"baz]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32700))
                .andExpect(jsonPath("$.error.message").value("Parse error"))
                .andExpect(jsonPath("$.id").value((Object) null));
    }

    @Test
    void invalidRequestObjectGivesInvalidRequest() throws Exception {
        rpc(newUser(), "{\"jsonrpc\": \"2.0\", \"method\": 1, \"params\": \"bar\"}")
                .andExpect(jsonPath("$.error.code").value(-32600))
                .andExpect(jsonPath("$.id").value((Object) null));
        rpc(newUser(), "{\"foo\": \"bar\", \"id\": 1}")
                .andExpect(jsonPath("$.error.code").value(-32600))
                .andExpect(jsonPath("$.id").value(1));
        rpc(newUser(), "{\"jsonrpc\": \"1.0\", \"method\": \"list_categories\", \"id\": 1}")
                .andExpect(jsonPath("$.error.code").value(-32600));
    }

    @Test
    void unknownMethodGivesMethodNotFound() throws Exception {
        rpc(newUser(), call("foobar", "{}", "1"))
                .andExpect(jsonPath("$.error.code").value(-32601))
                .andExpect(jsonPath("$.error.message").value("Method not found"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void invalidParamsGiveInvalidParamsWithDetails() throws Exception {
        FakeUser user = newUser();

        rpc(user, call("create_record", "{\"category_id\": 1}", "1"))
                .andExpect(jsonPath("$.error.code").value(-32602))
                .andExpect(jsonPath("$.error.data[0]").value("amount is required"));
        rpc(user, call("create_record", "{\"category_id\": 1, \"amount\": \"abc\"}", "2"))
                .andExpect(jsonPath("$.error.code").value(-32602));
        rpc(user, call("get_record", "{}", "3"))
                .andExpect(jsonPath("$.error.code").value(-32602));
        rpc(user, call("list_records", "[1, 2]", "4"))
                .andExpect(jsonPath("$.error.code").value(-32602));
        rpc(user, call("list_records", "{}", "5"))
                .andExpect(jsonPath("$.error.code").value(-32602));
    }

    @Test
    void rolesAndOwnershipAreEnforcedLikeInRest() throws Exception {
        FakeUser owner = newUser();
        FakeUser intruder = newUser();
        FakeUser auditor = newAuditor();
        long categoryId = createGlobalCategory("Rpc-rbac");
        long recordId = rpcCreateRecord(owner, categoryId, "10");

        rpc(auditor, call("create_record", "{\"category_id\": " + categoryId + ", \"amount\": 5}", "1"))
                .andExpect(jsonPath("$.error.code").value(-32003));
        rpc(auditor, call("delete_record", "{\"record_id\": " + recordId + "}", "2"))
                .andExpect(jsonPath("$.error.code").value(-32003));
        rpc(auditor, call("get_record", "{\"record_id\": " + recordId + "}", "3"))
                .andExpect(jsonPath("$.result.id").value((int) recordId));
        rpc(intruder, call("get_record", "{\"record_id\": " + recordId + "}", "4"))
                .andExpect(jsonPath("$.error.code").value(-32004));
        rpc(intruder, call("delete_record", "{\"record_id\": " + recordId + "}", "5"))
                .andExpect(jsonPath("$.error.code").value(-32004));
    }

    // ---------- batch and notifications

    @Test
    void batchReturnsOneResponsePerRequestWithMatchingIds() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Rpc-batch");
        String batch = "["
                + call("create_record", "{\"category_id\": " + categoryId + ", \"amount\": 1}", "1") + ", "
                + call("list_categories", "{}", "2") + ", "
                + call("foobar", "{}", "\"three\"")
                + "]";

        rpc(user, batch)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].result.status").value("created"))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].result").isArray())
                .andExpect(jsonPath("$[2].id").value("three"))
                .andExpect(jsonPath("$[2].error.code").value(-32601));
    }

    @Test
    void notificationsInsideABatchProduceNoResponse() throws Exception {
        FakeUser user = newUser();
        String batch = "["
                + call("list_categories", "{}", "1") + ", "
                + "{\"jsonrpc\": \"2.0\", \"method\": \"list_categories\", \"params\": {}}"
                + "]";

        rpc(user, batch)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(1));
    }

    @Test
    void aSingleNotificationGetsNoContent() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Rpc-notification");

        rpc(user, "{\"jsonrpc\": \"2.0\", \"method\": \"create_record\", \"params\": {\"category_id\": "
                + categoryId + ", \"amount\": 2}}")
                .andExpect(status().isNoContent());
        // the notification was still executed
        rpc(user, call("list_records", "{\"category_id\": " + categoryId + "}", "1"))
                .andExpect(jsonPath("$.result", hasSize(1)));
    }

    @Test
    void aBatchOfOnlyNotificationsGetsNoContent() throws Exception {
        rpc(newUser(), "[{\"jsonrpc\": \"2.0\", \"method\": \"list_categories\"},"
                + " {\"jsonrpc\": \"2.0\", \"method\": \"foobar\"}]")
                .andExpect(status().isNoContent());
    }

    @Test
    void emptyBatchIsAnInvalidRequest() throws Exception {
        rpc(newUser(), "[]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32600))
                .andExpect(jsonPath("$.id").value((Object) null));
    }

    @Test
    void invalidElementsInABatchEachGetAnInvalidRequestError() throws Exception {
        rpc(newUser(), "[1, 2]")
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].error.code").value(-32600))
                .andExpect(jsonPath("$[1].error.code").value(-32600));
    }
}
