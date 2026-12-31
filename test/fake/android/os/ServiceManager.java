package android.os;

/** the services of the car under test: the driver profiles', when it has them */
public final class ServiceManager {
    public static Object drivers;

    public static Object checkService(String name) {
        return drivers != null && name.equals("com.hkmc.userprofile")
                ? java.lang.reflect.Proxy.newProxyInstance(IBinder.class.getClassLoader(), new Class<?>[] { IBinder.class }, (p, m, a) -> null) : null;
    }

    public static String[] listServices() { return new String[0]; }
}
