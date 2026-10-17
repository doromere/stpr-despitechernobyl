package ru.despitechernobyl.core.pda;

/** Один объект сцены ПДА (рука или сам ПДА): сетка, имя текстуры и анимация. Данные приходят из pda.json. */
public final class PdaPart {

    public final String name;
    public final String texture;
    public final float[] positions; // x, y, z на вершину
    public final float[] normals;   // x, y, z на вершину
    public final float[] uvs;       // u, v на вершину
    public final int[] indices;     // по три на треугольник
    public final RigidTrack track;

    public PdaPart(String name, String texture, float[] positions, float[] normals, float[] uvs, int[] indices,
                   RigidTrack track) {
        int vertices = positions.length / 3;
        if (positions.length % 3 != 0 || normals.length != vertices * 3 || uvs.length != vertices * 2
                || indices.length % 3 != 0) {
            throw new IllegalArgumentException("inconsistent mesh arrays in part " + name);
        }
        for (int index : indices) {
            if (index < 0 || index >= vertices) {
                throw new IllegalArgumentException("index out of range in part " + name + ": " + index);
            }
        }
        this.name = name;
        this.texture = texture;
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        this.indices = indices;
        this.track = track;
    }
}
