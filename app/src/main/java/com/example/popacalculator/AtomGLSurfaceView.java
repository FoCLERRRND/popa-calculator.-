package com.example.popacalculator;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Interactive real-time 3D atom. Geometry is generated as high-resolution meshes;
 * electrons orbit continuously and the complete scene can be rotated and zoomed by touch.
 */
public final class AtomGLSurfaceView extends GLSurfaceView {
    private final AtomRenderer atomRenderer;
    private float previousX, previousY;
    private final ScaleGestureDetector scaleDetector;

    public AtomGLSurfaceView(Context context) {
        super(context);
        setEGLContextClientVersion(2);
        // Avoid requiring an 8-bit alpha EGL surface: many phones do not expose one,
        // which can leave GLSurfaceView showing only its background color.
        // RGB565 is widely supported by mobile EGL drivers and avoids exact RGB888 config failures.
        setEGLConfigChooser(5, 6, 5, 0, 16, 0);
        setPreserveEGLContextOnPause(true);
        atomRenderer = new AtomRenderer();
        setRenderer(atomRenderer);
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                atomRenderer.zoom(detector.getScaleFactor());
                return true;
            }
        });
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    public void setModel(int model) { queueEvent(() -> atomRenderer.setModel(model)); }

    @Override public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        if (event.getPointerCount() == 1) {
            float x = event.getX(), y = event.getY();
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                previousX = x; previousY = y;
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                atomRenderer.rotate((y - previousY) * 0.42f, (x - previousX) * 0.42f);
                previousX = x; previousY = y;
                return true;
            }
        }
        return true;
    }

    private static final class AtomRenderer implements GLSurfaceView.Renderer {
        private static final String VERTEX =
            "attribute vec3 aPosition; attribute vec3 aNormal;" +
            "uniform mat4 uMvp; uniform mat4 uModel;" +
            "varying vec3 vNormal; varying vec3 vPosition;" +
            "void main(){ vec4 p=uModel*vec4(aPosition,1.0); vPosition=p.xyz;" +
            "vNormal=aNormal; gl_Position=uMvp*vec4(aPosition,1.0); }";
        private static final String FRAGMENT =
            "precision mediump float; uniform vec4 uColor; uniform vec3 uLight;" +
            "varying vec3 vNormal; varying vec3 vPosition;" +
            "void main(){ vec3 n=normalize(vNormal); vec3 l=normalize(uLight-vPosition);" +
            "vec3 v=normalize(vec3(0.0,0.0,5.0)-vPosition); vec3 h=normalize(l+v);" +
            "float diff=max(dot(n,l),0.0); float spec=pow(max(dot(n,h),0.0),48.0);" +
            "float rim=pow(1.0-max(dot(n,v),0.0),2.0);" +
            "vec3 c=uColor.rgb*(0.24+0.76*diff)+vec3(0.72)*spec+uColor.rgb*0.22*rim;" +
            "gl_FragColor=vec4(c,uColor.a); }";

        private int program, aPosition, aNormal, uMvp, uModel, uColor, uLight;
        private Mesh sphere, orbit, cylinder;
        private volatile int modelType = 0;
        private int width, height;
        private final float[] projection = new float[16];
        private final float[] view = new float[16];
        private final float[] vp = new float[16];
        private final float[] model = new float[16];
        private final float[] mvp = new float[16];
        private final float[] temp = new float[16];
        private final float[] point = new float[4];
        private volatile float yaw = -18f, pitch = 16f, zoom = 5.0f;
        private float time = 0f;
        private long lastFrame;

        AtomRenderer() {
            Matrix.setLookAtM(view, 0, 0, 0, 5.2f, 0, 0, 0, 0, 1, 0);
        }

        void setModel(int model) { modelType = Math.max(0, Math.min(2, model)); }
        void rotate(float dy, float dx) {
            pitch = Math.max(-78f, Math.min(78f, pitch + dy));
            yaw += dx;
        }
        void zoom(float factor) { zoom = Math.max(2.0f, Math.min(6.5f, zoom / factor)); }

        @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
            GLES20.glClearColor(0.025f, 0.035f, 0.06f, 1f);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            GLES20.glDisable(GLES20.GL_CULL_FACE);
            GLES20.glDisable(GLES20.GL_BLEND);
            program = createProgram(VERTEX, FRAGMENT);
            aPosition = GLES20.glGetAttribLocation(program, "aPosition");
            aNormal = GLES20.glGetAttribLocation(program, "aNormal");
            uMvp = GLES20.glGetUniformLocation(program, "uMvp");
            uModel = GLES20.glGetUniformLocation(program, "uModel");
            uColor = GLES20.glGetUniformLocation(program, "uColor");
            uLight = GLES20.glGetUniformLocation(program, "uLight");
            sphere = makeSphere(28, 18);
            orbit = makeTorus(144, 10, 1.62f, 0.032f);
            cylinder = makeCylinder(24, 2);
            lastFrame = System.nanoTime();
        }

        @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
            width = w; height = h;
            GLES20.glViewport(0, 0, w, h);
            Matrix.perspectiveM(projection, 0, 52f, (float)w / Math.max(1, h), 0.1f, 40f);
        }

        @Override public void onDrawFrame(GL10 gl) {
            long now = System.nanoTime();
            // Cap the scene at ~30 FPS: keeps orbit motion fluid while reducing heat and battery use.
            long elapsed = now - lastFrame;
            if (elapsed < 33_000_000L) {
                try { Thread.sleep(Math.max(1L, (33_000_000L - elapsed) / 1_000_000L)); }
                catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                now = System.nanoTime();
            }
            float dt = Math.min(0.05f, (now - lastFrame) / 1.0e9f);
            lastFrame = now;
            time += dt;
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            GLES20.glUseProgram(program);
            GLES20.glUniform3f(uLight, -3.2f, 4.5f, 4.0f);
            Matrix.setLookAtM(view, 0, 0, 0, zoom, 0, 0, 0, 0, 1, 0);
            Matrix.multiplyMM(temp, 0, projection, 0, view, 0);
            Matrix.setIdentityM(model, 0);
            Matrix.rotateM(model, 0, pitch, 1, 0, 0);
            Matrix.rotateM(model, 0, yaw + time * 5.0f, 0, 1, 0);
            Matrix.multiplyMM(vp, 0, temp, 0, model, 0);

            if (modelType == 0) drawAtom();
            else if (modelType == 1) drawWaterMolecule();
            else drawCrystalLattice();


        }


        private void drawAtom() {
            drawOrbit(0xff75bfff, 0.88f, 0f, 0f, 0f);
            drawOrbit(0xff9a8cff, 0.78f, 58f, 0f, 0f);
            drawOrbit(0xff72e0df, 0.82f, -54f, 0f, 68f);
            drawSphere(0.30f, 0f, 0f, 0f, 0xff9ab9d7);
            float[][] nucleons = {
                {-0.20f,0.10f,0.13f},{0.12f,0.20f,0.10f},{0.20f,-0.10f,0.12f},
                {-0.12f,-0.19f,0.12f},{0.02f,0.03f,0.29f},{-0.18f,0.05f,-0.17f},
                {0.15f,0.12f,-0.17f},{0.17f,-0.18f,-0.10f},{-0.12f,-0.16f,-0.17f},
                {0.00f,0.22f,-0.05f},{-0.24f,-0.02f,0.00f}
            };
            for (int i=0;i<nucleons.length;i++) {
                float[] n=nucleons[i];
                float pulse=1f+0.025f*(float)Math.sin(time*2.1f+i);
                drawSphere(0.145f*pulse,n[0],n[1],n[2],(i%2==0)?0xffc7d9ec:0xff6d91b8);
            }
            drawElectron(0,1.62f,time*1.35f,0f,0f,0f);
            drawElectron(1,1.62f,time*1.08f+2.35f,58f,0f,0f);
            drawElectron(2,1.62f,-time*0.92f+4.2f,-54f,0f,68f);
        }

        private void drawWaterMolecule() {
            float[] h1={-0.62f,0.34f,0.02f}, h2={0.62f,0.34f,-0.02f};
            drawBond(0,0,0,h1[0],h1[1],h1[2],0.075f,0xffa8bfd8);
            drawBond(0,0,0,h2[0],h2[1],h2[2],0.075f,0xffa8bfd8);
            drawSphere(0.34f,0,0,0,0xffe76c75);
            drawSphere(0.19f,h1[0],h1[1],h1[2],0xffe9f1fb);
            drawSphere(0.19f,h2[0],h2[1],h2[2],0xffe9f1fb);
            drawSphere(0.045f,0,0.18f,0,0xffffb1a6);
        }

        private void drawCrystalLattice() {
            float spacing=0.62f;
            for(int x=0;x<3;x++) for(int y=0;y<3;y++) for(int z=0;z<3;z++) {
                float px=(x-1)*spacing, py=(y-1)*spacing, pz=(z-1)*spacing;
                if(x<2) drawBond(px,py,pz,px+spacing,py,pz,0.026f,0xff6c9ebd);
                if(y<2) drawBond(px,py,pz,px,py+spacing,pz,0.026f,0xff6c9ebd);
                if(z<2) drawBond(px,py,pz,px,py,pz+spacing,0.026f,0xff6c9ebd);
            }
            for(int x=0;x<3;x++) for(int y=0;y<3;y++) for(int z=0;z<3;z++) {
                float px=(x-1)*spacing, py=(y-1)*spacing, pz=(z-1)*spacing;
                float pulse=1f+0.035f*(float)Math.sin(time*1.7f+x*1.4f+y+z*0.7f);
                int color=((x+y+z)%2==0)?0xffc7dced:0xff6d9fc6;
                drawSphere(0.135f*pulse,px,py,pz,color);
            }
        }

        private void drawBond(float ax,float ay,float az,float bx,float by,float bz,float radius,int color) {
            float dx=bx-ax,dy=by-ay,dz=bz-az;
            float length=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
            if(length<0.0001f) return;
            float angle=(float)Math.toDegrees(Math.acos(Math.max(-1f,Math.min(1f,dy/length))));
            float rx=dz, rz=-dx;
            float axisLength=(float)Math.sqrt(rx*rx+rz*rz);
            if(axisLength<0.0001f){rx=1f;rz=0f;} else {rx/=axisLength;rz/=axisLength;}
            Matrix.setIdentityM(model,0);
            Matrix.rotateM(model,0,pitch,1,0,0);
            Matrix.rotateM(model,0,yaw+time*5f,0,1,0);
            Matrix.translateM(model,0,(ax+bx)*0.5f,(ay+by)*0.5f,(az+bz)*0.5f);
            Matrix.rotateM(model,0,angle,rx,0f,rz);
            Matrix.scaleM(model,0,radius,length,radius);
            Matrix.multiplyMM(mvp,0,temp,0,model,0);
            drawMesh(cylinder,model,mvp,color,1f);
        }

        private void drawOrbit(int color, float alpha, float rx, float ry, float rz) {
            Matrix.setIdentityM(model,0);
            Matrix.rotateM(model,0,pitch,1,0,0);
            Matrix.rotateM(model,0,yaw+time*5f,0,1,0);
            Matrix.rotateM(model,0,rx,1,0,0);
            Matrix.rotateM(model,0,ry,0,1,0);
            Matrix.rotateM(model,0,rz,0,0,1);
            Matrix.multiplyMM(mvp,0,temp,0,model,0);
            drawMesh(orbit,model,mvp,color,alpha);
        }

        private void drawElectron(int index, float radius, float angle,
                                  float rx, float ry, float rz) {
            float a=(float)Math.toRadians(angle*57.29578f);
            float[] local={radius*(float)Math.cos(a),radius*(float)Math.sin(a),0f,1f};
            Matrix.setIdentityM(model,0);
            Matrix.rotateM(model,0,rx,1,0,0);
            Matrix.rotateM(model,0,ry,0,1,0);
            Matrix.rotateM(model,0,rz,0,0,1);
            Matrix.multiplyMV(point,0,model,0,local,0);
            int c=index==0?0xffa8dcff:(index==1?0xffc4b5ff:0xff8df4ed);
            drawSphere(0.115f,point[0],point[1],point[2],c);
        }

        private void drawSphere(float radius,float x,float y,float z,int color) {
            Matrix.setIdentityM(model,0);
            Matrix.rotateM(model,0,pitch,1,0,0);
            Matrix.rotateM(model,0,yaw+time*5f,0,1,0);
            Matrix.translateM(model,0,x,y,z);
            Matrix.scaleM(model,0,radius,radius,radius);
            Matrix.multiplyMM(mvp,0,temp,0,model,0);
            drawMesh(sphere,model,mvp,color,1f);
        }

        private void drawMesh(Mesh mesh,float[] transform,float[] matrix,int color,float alpha) {
            GLES20.glUniformMatrix4fv(uMvp,1,false,matrix,0);
            GLES20.glUniformMatrix4fv(uModel,1,false,transform,0);
            float r=((color>>16)&255)/255f, g=((color>>8)&255)/255f, b=(color&255)/255f;
            GLES20.glUniform4f(uColor,r,g,b,alpha);
            mesh.positions.position(0); mesh.normals.position(0);
            GLES20.glEnableVertexAttribArray(aPosition);
            GLES20.glEnableVertexAttribArray(aNormal);
            GLES20.glVertexAttribPointer(aPosition,3,GLES20.GL_FLOAT,false,0,mesh.positions);
            GLES20.glVertexAttribPointer(aNormal,3,GLES20.GL_FLOAT,false,0,mesh.normals);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,mesh.count);
            GLES20.glDisableVertexAttribArray(aPosition);
            GLES20.glDisableVertexAttribArray(aNormal);
        }

        private static Mesh makeSphere(int slices,int stacks) {
            List<Float> p=new ArrayList<>(), n=new ArrayList<>();
            for(int y=0;y<stacks;y++) for(int x=0;x<slices;x++) {
                float u0=(float)x/slices, u1=(float)(x+1)/slices;
                float v0=(float)y/stacks, v1=(float)(y+1)/stacks;
                addSphereVertex(p,n,u0,v0); addSphereVertex(p,n,u1,v0); addSphereVertex(p,n,u1,v1);
                addSphereVertex(p,n,u0,v0); addSphereVertex(p,n,u1,v1); addSphereVertex(p,n,u0,v1);
            }
            return new Mesh(toBuffer(p),toBuffer(n),p.size()/3);
        }

        private static void addSphereVertex(List<Float> p,List<Float> n,float u,float v) {
            double theta=u*Math.PI*2, phi=v*Math.PI;
            float x=(float)(Math.sin(phi)*Math.cos(theta));
            float y=(float)Math.cos(phi);
            float z=(float)(Math.sin(phi)*Math.sin(theta));
            p.add(x);p.add(y);p.add(z);n.add(x);n.add(y);n.add(z);
        }


        private static Mesh makeCylinder(int segments,int stacks) {
            List<Float> p=new ArrayList<>(), n=new ArrayList<>();
            for(int y=0;y<stacks;y++) for(int x=0;x<segments;x++) {
                float u0=(float)x/segments,u1=(float)(x+1)/segments;
                float v0=(float)y/stacks,v1=(float)(y+1)/stacks;
                addCylinderVertex(p,n,u0,v0);addCylinderVertex(p,n,u1,v1);addCylinderVertex(p,n,u1,v0);
                addCylinderVertex(p,n,u0,v0);addCylinderVertex(p,n,u0,v1);addCylinderVertex(p,n,u1,v1);
            }
            return new Mesh(toBuffer(p),toBuffer(n),p.size()/3);
        }
        private static void addCylinderVertex(List<Float> p,List<Float> n,float u,float v) {
            double a=u*Math.PI*2;
            float x=(float)Math.cos(a),z=(float)Math.sin(a),y=v-0.5f;
            p.add(x);p.add(y);p.add(z);n.add(x);n.add(0f);n.add(z);
        }

        private static Mesh makeTorus(int segments,int sides,float major,float minor) {
            List<Float> p=new ArrayList<>(), n=new ArrayList<>();
            for(int i=0;i<segments;i++) for(int j=0;j<sides;j++) {
                float u0=(float)i/segments,u1=(float)(i+1)/segments;
                float v0=(float)j/sides,v1=(float)(j+1)/sides;
                addTorusVertex(p,n,u0,v0,major,minor);addTorusVertex(p,n,u1,v0,major,minor);addTorusVertex(p,n,u1,v1,major,minor);
                addTorusVertex(p,n,u0,v0,major,minor);addTorusVertex(p,n,u1,v1,major,minor);addTorusVertex(p,n,u0,v1,major,minor);
            }
            return new Mesh(toBuffer(p),toBuffer(n),p.size()/3);
        }

        private static void addTorusVertex(List<Float> p,List<Float> n,float u,float v,float major,float minor) {
            double a=u*Math.PI*2,b=v*Math.PI*2;
            float ring=(float)Math.cos(b);
            float nx=ring*(float)Math.cos(a), ny=ring*(float)Math.sin(a), nz=(float)Math.sin(b);
            p.add((major+minor*ring)*(float)Math.cos(a));
            p.add((major+minor*ring)*(float)Math.sin(a));
            p.add(minor*nz);
            n.add(nx);n.add(ny);n.add(nz);
        }

        private static FloatBuffer toBuffer(List<Float> values) {
            float[] data=new float[values.size()];
            for(int i=0;i<data.length;i++) data[i]=values.get(i);
            FloatBuffer buffer=ByteBuffer.allocateDirect(data.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            buffer.put(data).position(0);
            return buffer;
        }

        private static int createProgram(String vertex,String fragment) {
            int vs=compile(GLES20.GL_VERTEX_SHADER,vertex), fs=compile(GLES20.GL_FRAGMENT_SHADER,fragment);
            int p=GLES20.glCreateProgram(); GLES20.glAttachShader(p,vs); GLES20.glAttachShader(p,fs); GLES20.glLinkProgram(p);
            int[] ok=new int[1]; GLES20.glGetProgramiv(p,GLES20.GL_LINK_STATUS,ok,0);
            if(ok[0]==0) throw new RuntimeException("3D shader link failed: "+GLES20.glGetProgramInfoLog(p));
            GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);return p;
        }
        private static int compile(int type,String source) {
            int shader=GLES20.glCreateShader(type);GLES20.glShaderSource(shader,source);GLES20.glCompileShader(shader);
            int[] ok=new int[1];GLES20.glGetShaderiv(shader,GLES20.GL_COMPILE_STATUS,ok,0);
            if(ok[0]==0) throw new RuntimeException("3D shader compile failed: "+GLES20.glGetShaderInfoLog(shader));
            return shader;
        }

        private static final class Mesh {
            final FloatBuffer positions,normals; final int count;
            Mesh(FloatBuffer p,FloatBuffer n,int c){positions=p;normals=n;count=c;}
        }
    }
}