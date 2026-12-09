package ua.kpi.expenses.rpc;

/**
 * An error that is reported to the client as a JSON-RPC 2.0 error object.
 */
public class JsonRpcException extends RuntimeException {

    private final int code;
    private final transient Object data;

    /**
     * Creates the exception.
     *
     * @param code    JSON-RPC error code
     * @param message short description
     * @param data    optional details (may be null)
     */
    public JsonRpcException(int code, String message, Object data) {
        super(message);
        this.code = code;
        this.data = data;
    }

    public int getCode() {
        return code;
    }

    public Object getData() {
        return data;
    }
}
