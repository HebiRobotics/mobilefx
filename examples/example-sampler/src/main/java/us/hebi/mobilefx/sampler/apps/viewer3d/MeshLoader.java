package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.shape.VertexFormat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the .mesh files that are written by convert.py. There is one mesh view per material, and the id of the view is
 * the name of the material.
 */
final class MeshLoader {

    static List<MeshView> load(Class<?> owner, String resource) {
        try (InputStream in = owner.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("no resource " + resource);
            }
            return read(ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<MeshView> read(ByteBuffer data) {
        if (data.getInt() != MAGIC || data.getInt() != VERSION) {
            throw new IllegalArgumentException("not a version " + VERSION + " mesh file");
        }
        int count = data.getInt();
        var views = new ArrayList<MeshView>(count);
        for (int i = 0; i < count; i++) {
            var name = new byte[Byte.toUnsignedInt(data.get())];
            data.get(name);
            var material = new PhongMaterial(readColor(data));
            material.setSpecularColor(readColor(data));
            material.setSpecularPower(data.getFloat());

            int points = data.getInt();
            int triangles = data.getInt();
            var mesh = new TriangleMesh(VertexFormat.POINT_NORMAL_TEXCOORD);
            mesh.getPoints().addAll(readFloats(data, 3 * points));
            mesh.getNormals().addAll(readFloats(data, 3 * points));
            mesh.getTexCoords().addAll(0, 0);
            // Every corner has a point, a normal, and a texture coordinate. The normal has the same index as the point.
            var faces = new int[9 * triangles];
            for (int corner = 0; corner < 3 * triangles; corner++) {
                int point = Short.toUnsignedInt(data.getShort());
                faces[3 * corner] = point;
                faces[3 * corner + 1] = point;
            }
            mesh.getFaces().addAll(faces);

            var view = new MeshView(mesh);
            view.setId(new String(name, StandardCharsets.UTF_8));
            view.setMaterial(material);
            views.add(view);
        }
        return views;
    }

    static int countTriangles(MeshView view) {
        return ((TriangleMesh) view.getMesh()).getFaces().size() / 9;
    }

    private static Color readColor(ByteBuffer data) {
        return Color.color(data.getFloat(), data.getFloat(), data.getFloat());
    }

    private static float[] readFloats(ByteBuffer data, int count) {
        var values = new float[count];
        data.asFloatBuffer().get(values);
        data.position(data.position() + 4 * count);
        return values;
    }

    private static final int MAGIC = 'M' | 'E' << 8 | 'S' << 16 | 'H' << 24;
    private static final int VERSION = 1;

    private MeshLoader() {
    }

}
