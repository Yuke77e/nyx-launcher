package dev.noir.launcher;

import java.lang.reflect.Method;

/**
 * Run as root by leger.sh with app_process: asks the unit's emmc_service to write /great/logo/bootlogo.bmp to the
 * logo partition, the call its factory screen makes (emmc_exec(2)). Never runs inside Nyx.
 */
public final class LogoWriter {
    public static void main(String[] args) {
        try {
            Object binder = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "emmc_service");
            if (binder == null) { System.out.println("service emmc_service absent"); System.exit(2); }
            Class<?> ib = Class.forName("android.os.IBinder");
            String name = (String) ib.getMethod("getInterfaceDescriptor").invoke(binder);
            Object service = Class.forName(name + "$Stub").getMethod("asInterface", ib).invoke(null, binder);
            for (Method m : service.getClass().getMethods())
                if (m.getName().equals("emmc_exec") && m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == int.class) {
                    Object r = m.invoke(service, 2);
                    System.out.println("ecrit " + r);
                    System.exit(0);
                }
            StringBuilder s = new StringBuilder(name + " :");
            for (Method m : service.getClass().getMethods()) if (m.getDeclaringClass() != Object.class) s.append(' ').append(m.getName());
            System.out.println(s);
            System.exit(3);
        } catch (Throwable e) {
            System.out.println("erreur " + (e.getCause() != null ? e.getCause() : e));
            System.exit(1);
        }
    }
}
