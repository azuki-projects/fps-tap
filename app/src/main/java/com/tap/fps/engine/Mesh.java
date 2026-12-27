package com.tap.fps.engine;

import android.opengl.GLES20;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

public class Mesh {
    private static final int BYTES_PER_FLOAT = 4;
    private static final int FLOATS_PER_VERTEX = 8; // pos(3), normal(3), uv(2)
    private static final int STRIDE = FLOATS_PER_VERTEX * BYTES_PER_FLOAT;

    private final FloatBuffer vertexBuffer;
    private final ShortBuffer indexBuffer;
    private final int indexCount;
    private int vbo = 0;
    private int ibo = 0;
    private boolean uploaded = false;

    public Mesh(float[] vertices, short[] indices) {
        this.indexCount = indices.length;
        this.vertexBuffer = ByteBuffer.allocateDirect(vertices.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        this.vertexBuffer.put(vertices).position(0);

        this.indexBuffer = ByteBuffer.allocateDirect(indices.length * 2)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        this.indexBuffer.put(indices).position(0);
    }

    public void upload() {
        int[] bufs = new int[2];
        GLES20.glGenBuffers(2, bufs, 0);
        vbo = bufs[0];
        ibo = bufs[1];

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertexBuffer.capacity() * 4, vertexBuffer, GLES20.GL_STATIC_DRAW);

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indexBuffer.capacity() * 2, indexBuffer, GLES20.GL_STATIC_DRAW);

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
        uploaded = true;
    }

    public void draw(int posLoc, int normLoc, int uvLoc) {
        if (!uploaded) upload();
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);

        GLES20.glEnableVertexAttribArray(posLoc);
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, STRIDE, 0);
        if (normLoc >= 0) {
            GLES20.glEnableVertexAttribArray(normLoc);
            GLES20.glVertexAttribPointer(normLoc, 3, GLES20.GL_FLOAT, false, STRIDE, 3 * BYTES_PER_FLOAT);
        }
        if (uvLoc >= 0) {
            GLES20.glEnableVertexAttribArray(uvLoc);
            GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, STRIDE, 6 * BYTES_PER_FLOAT);
        }
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0);

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    public void release() {
        if (uploaded) {
            int[] bufs = {vbo, ibo};
            GLES20.glDeleteBuffers(2, bufs, 0);
            vbo = ibo = 0;
            uploaded = false;
        }
    }
}
