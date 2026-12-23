import java.io.*;
import java.nio.file.*;
import java.util.stream.*;

/** Takes MethodParameters out of class files: javac 21 writes nameless ones, and older D8 stumbles over them. */
public class Strip {
    public static void main(String[] a) throws IOException {
        try (Stream<Path> s = Files.walk(Paths.get(a[0]))) {
            for (Path p : s.filter(x -> x.toString().endsWith(".class")).collect(Collectors.toList())) Files.write(p, strip(Files.readAllBytes(p)));
        }
    }

    static byte[] strip(byte[] b) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(in.readInt()); out.writeInt(in.readInt());
        int n = in.readUnsignedShort(), drop = -1;
        out.writeShort(n);
        for (int i = 1; i < n; i++) {
            int t = in.readUnsignedByte();
            out.writeByte(t);
            if (t == 1) { byte[] s = new byte[in.readUnsignedShort()]; in.readFully(s); out.writeShort(s.length); out.write(s); if (new String(s, "UTF-8").equals("MethodParameters")) drop = i; }
            else { int l = t == 5 || t == 6 ? 8 : t == 15 ? 3 : t == 7 || t == 8 || t == 16 || t == 19 || t == 20 ? 2 : 4; copy(in, out, l); if (l == 8) i++; }
        }
        copy(in, out, 6);
        int k = in.readUnsignedShort(); out.writeShort(k); copy(in, out, 2 * k);
        for (int part = 0; part < 2; part++) {  // fields, then methods
            int m = in.readUnsignedShort(); out.writeShort(m);
            for (int i = 0; i < m; i++) {
                copy(in, out, 6);
                int at = in.readUnsignedShort(), kept = 0;
                ByteArrayOutputStream some = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(some);
                for (int j = 0; j < at; j++) {
                    int name = in.readUnsignedShort(); byte[] v = new byte[in.readInt()]; in.readFully(v);
                    if (name == drop) continue;
                    o.writeShort(name); o.writeInt(v.length); o.write(v); kept++;
                }
                out.writeShort(kept); out.write(some.toByteArray());
            }
        }
        for (int c; (c = in.read()) >= 0; ) out.write(c);
        return bytes.toByteArray();
    }

    static void copy(DataInputStream in, DataOutputStream out, int n) throws IOException { byte[] x = new byte[n]; in.readFully(x); out.write(x); }
}
