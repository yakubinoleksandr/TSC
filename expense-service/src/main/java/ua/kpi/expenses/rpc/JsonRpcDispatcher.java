package ua.kpi.expenses.rpc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ua.kpi.expenses.category.CategoryService;
import ua.kpi.expenses.category.CreateCategoryRequest;
import ua.kpi.expenses.common.BadRequestException;
import ua.kpi.expenses.common.ForbiddenException;
import ua.kpi.expenses.common.NotFoundException;
import ua.kpi.expenses.common.ServiceUnavailableException;
import ua.kpi.expenses.common.UnauthorizedException;
import ua.kpi.expenses.expense.CreateRecordRequest;
import ua.kpi.expenses.expense.ExpenseRecordResponse;
import ua.kpi.expenses.expense.ExpenseRecordService;
import ua.kpi.expenses.security.CurrentUser;

/**
 * JSON-RPC 2.0 engine: parses single and batch requests, runs the methods with the same services (and
 * therefore the same role rules) as the REST API, and builds spec-compliant responses.
 *
 * <p>Standard error codes: -32700 parse error, -32600 invalid request, -32601 method not found,
 * -32602 invalid params, -32603 internal error. Application codes: -32001 unauthorized, -32002 service
 * unavailable, -32003 forbidden, -32004 not found.
 */
@Component
public class JsonRpcDispatcher {

    static final int PARSE_ERROR = -32700;
    static final int INVALID_REQUEST = -32600;
    static final int METHOD_NOT_FOUND = -32601;
    static final int INVALID_PARAMS = -32602;
    static final int INTERNAL_ERROR = -32603;
    static final int UNAUTHORIZED = -32001;
    static final int SERVICE_UNAVAILABLE = -32002;
    static final int FORBIDDEN = -32003;
    static final int NOT_FOUND = -32004;

    private static final Logger LOG = LoggerFactory.getLogger(JsonRpcDispatcher.class);
    private static final String JSONRPC = "jsonrpc";
    private static final String VERSION = "2.0";
    private static final String RECORD_ID = "record_id";
    private static final String STATUS = "status";

    /** A JSON-RPC method implementation. */
    @FunctionalInterface
    private interface RpcMethod {
        JsonNode call(JsonNode params, CurrentUser actor);
    }

    private final ObjectMapper mapper;
    private final Validator validator;
    private final ExpenseRecordService records;
    private final CategoryService categories;
    private final Map<String, RpcMethod> methods = new LinkedHashMap<>();

    /**
     * Creates the dispatcher and registers all methods.
     *
     * @param mapper     JSON mapper
     * @param validator  bean validator for params
     * @param records    record service
     * @param categories category service
     */
    public JsonRpcDispatcher(ObjectMapper mapper, Validator validator, ExpenseRecordService records,
                             CategoryService categories) {
        this.mapper = mapper;
        this.validator = validator;
        this.records = records;
        this.categories = categories;
        methods.put("create_record", this::createRecord);
        methods.put("get_record", this::getRecord);
        methods.put("list_records", this::listRecords);
        methods.put("delete_record", this::deleteRecord);
        methods.put("list_categories", this::listCategories);
        methods.put("create_category", this::createCategory);
    }

    /**
     * Handles a raw request body.
     *
     * @param body  request text (a single request object or a batch array)
     * @param actor authenticated caller
     * @return the response object or array, or null when nothing must be returned (notifications only)
     */
    public JsonNode handle(String body, CurrentUser actor) {
        JsonNode root;
        try {
            root = body == null ? null : mapper.readTree(body);
        } catch (JsonProcessingException ex) {
            return error(NullNode.instance, PARSE_ERROR, "Parse error", null);
        }
        if (root == null || root.isMissingNode()) {
            return error(NullNode.instance, PARSE_ERROR, "Parse error", null);
        }
        if (root.isArray()) {
            if (root.isEmpty()) {
                return error(NullNode.instance, INVALID_REQUEST, "Invalid Request", "batch must not be empty");
            }
            ArrayNode responses = mapper.createArrayNode();
            for (JsonNode element : root) {
                JsonNode response = handleOne(element, actor);
                if (response != null) {
                    responses.add(response);
                }
            }
            return responses.isEmpty() ? null : responses;
        }
        return handleOne(root, actor);
    }

    private JsonNode handleOne(JsonNode node, CurrentUser actor) {
        if (!node.isObject()) {
            return error(NullNode.instance, INVALID_REQUEST, "Invalid Request", "request must be an object");
        }
        boolean notification = !node.has("id");
        JsonNode id = notification ? NullNode.instance : node.get("id");
        if (!(id.isTextual() || id.isNumber() || id.isNull())) {
            return error(NullNode.instance, INVALID_REQUEST, "Invalid Request",
                    "id must be a string, a number or null");
        }
        JsonNode version = node.get(JSONRPC);
        JsonNode method = node.get("method");
        JsonNode params = node.get("params");
        if (version == null || !version.isTextual() || !VERSION.equals(version.asText())) {
            return error(id, INVALID_REQUEST, "Invalid Request", "jsonrpc must be \"2.0\"");
        }
        if (method == null || !method.isTextual()) {
            return error(id, INVALID_REQUEST, "Invalid Request", "method must be a string");
        }
        if (params != null && !params.isObject() && !params.isArray()) {
            return error(id, INVALID_REQUEST, "Invalid Request", "params must be an object or an array");
        }

        RpcMethod handler = methods.get(method.asText());
        try {
            if (handler == null) {
                throw new JsonRpcException(METHOD_NOT_FOUND, "Method not found", method.asText());
            }
            JsonNode result = handler.call(params, actor);
            return notification ? null : success(id, result);
        } catch (JsonRpcException ex) {
            return notification ? null : error(id, ex.getCode(), ex.getMessage(), ex.getData());
        } catch (NotFoundException ex) {
            return notification ? null : error(id, NOT_FOUND, "Not found", ex.getMessage());
        } catch (ForbiddenException ex) {
            return notification ? null : error(id, FORBIDDEN, "Forbidden", ex.getMessage());
        } catch (UnauthorizedException ex) {
            return notification ? null : error(id, UNAUTHORIZED, "Unauthorized", ex.getMessage());
        } catch (ServiceUnavailableException ex) {
            return notification ? null : error(id, SERVICE_UNAVAILABLE, "Service unavailable", ex.getMessage());
        } catch (BadRequestException ex) {
            return notification ? null : error(id, INVALID_PARAMS, "Invalid params", ex.getMessage());
        } catch (RuntimeException ex) {
            LOG.error("Unexpected error in JSON-RPC method {}", method.asText(), ex);
            return notification ? null : error(id, INTERNAL_ERROR, "Internal error", null);
        }
    }

    // ---------- methods

    private JsonNode createRecord(JsonNode params, CurrentUser actor) {
        ExpenseRecordResponse created = records.create(actor, params(params, CreateRecordRequest.class));
        ObjectNode result = mapper.createObjectNode();
        result.put(RECORD_ID, created.id());
        result.put(STATUS, "created");
        return result;
    }

    private JsonNode getRecord(JsonNode params, CurrentUser actor) {
        return mapper.valueToTree(records.getById(actor, params(params, RecordIdParams.class).recordId()));
    }

    private JsonNode listRecords(JsonNode params, CurrentUser actor) {
        ListRecordsParams filter = params(params, ListRecordsParams.class);
        return mapper.valueToTree(records.find(actor, filter.userId(), filter.categoryId()));
    }

    private JsonNode deleteRecord(JsonNode params, CurrentUser actor) {
        long id = params(params, RecordIdParams.class).recordId();
        records.delete(actor, id);
        ObjectNode result = mapper.createObjectNode();
        result.put(RECORD_ID, id);
        result.put(STATUS, "deleted");
        return result;
    }

    private JsonNode listCategories(JsonNode params, CurrentUser actor) {
        return mapper.valueToTree(categories.findVisible(actor, params(params, ListCategoriesParams.class).userId()));
    }

    private JsonNode createCategory(JsonNode params, CurrentUser actor) {
        CreateCategoryRequest request = params(params, CreateCategoryRequest.class);
        return mapper.valueToTree(categories.createPersonal(actor, request.name(), request.userId()));
    }

    // ---------- helpers

    private <T> T params(JsonNode params, Class<T> type) {
        JsonNode source = params == null || params.isNull() ? mapper.createObjectNode() : params;
        if (!source.isObject()) {
            throw new JsonRpcException(INVALID_PARAMS, "Invalid params", "params must be an object (by name)");
        }
        T value;
        try {
            value = mapper.treeToValue(source, type);
        } catch (JsonProcessingException ex) {
            throw new JsonRpcException(INVALID_PARAMS, "Invalid params", ex.getOriginalMessage());
        }
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            List<String> messages = violations.stream().map(ConstraintViolation::getMessage).sorted().toList();
            throw new JsonRpcException(INVALID_PARAMS, "Invalid params", messages);
        }
        return value;
    }

    private ObjectNode success(JsonNode id, JsonNode result) {
        ObjectNode response = mapper.createObjectNode();
        response.put(JSONRPC, VERSION);
        response.set("result", result);
        response.set("id", id);
        return response;
    }

    private ObjectNode error(JsonNode id, int code, String message, Object data) {
        ObjectNode error = mapper.createObjectNode();
        error.put("code", code);
        error.put("message", message);
        if (data != null) {
            error.set("data", mapper.valueToTree(data));
        }
        ObjectNode response = mapper.createObjectNode();
        response.put(JSONRPC, VERSION);
        response.set("error", error);
        response.set("id", id);
        return response;
    }
}
