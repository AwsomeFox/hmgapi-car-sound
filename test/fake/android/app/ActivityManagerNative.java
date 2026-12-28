package android.app;

/** the way to Android's settings: here, a map that a test can close */
public final class ActivityManagerNative {
    public static java.util.Map<String, String> system;
    public static boolean closed;

    public static Object getDefault() { return new ActivityManagerNative(); }

    public Holder getContentProviderExternal(String name, int user, android.os.Binder token) {
        if (closed || !name.equals("settings")) throw new SecurityException("closed");
        return new Holder();
    }

    public void removeContentProviderExternal(String name, android.os.Binder token) {}

    public static class Holder {
        public Provider provider = new Provider();
    }

    public static class Provider {
        public android.os.Bundle call(String pkg, String method, String name, android.os.Bundle args) {
            android.os.Bundle b = new android.os.Bundle();
            if (method.equals("GET_system")) b.putString("value", system.get(name));
            else if (method.equals("PUT_system")) system.put(name, args.getString("value"));
            else throw new IllegalArgumentException(method);
            return b;
        }
    }
}
