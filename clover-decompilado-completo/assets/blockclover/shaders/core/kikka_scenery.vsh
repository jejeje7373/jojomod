#version 330
layout(std140) uniform KikkaStage { mat4 Clip; vec4 EyeShot; ivec4 Material; };
in vec3 Position;
in vec2 SurfaceUv;
in vec4 Paint;
in vec4 OriginYaw;
in vec4 SizeLayer;
out vec3 relativePoint;
out vec3 localPoint;
out vec2 uv;
out vec3 pigment;
flat out int layer;

void main() {
    int mode=Material.x;
    vec3 p=Position*SizeLayer.xyz;
    if(mode==6){
        float hip=min(SizeLayer.x,SizeLayer.z)*.48;
        if(Position.y>.99){
            if(SizeLayer.x>SizeLayer.z){p.x=sign(Position.z)*(SizeLayer.x*.5-hip);p.z=0.;}
            else p.z=sign(Position.z)*(SizeLayer.z*.5-hip);
        }else if(SizeLayer.x>SizeLayer.z){p.x=Position.z*SizeLayer.x;p.z=-Position.x*SizeLayer.z;}
    }
    float s=sin(OriginYaw.w),c=cos(OriginYaw.w);
    // Subtract the detached eye before projection to retain facade/roof precision.
    relativePoint=vec3(c*p.x+s*p.z,p.y,-s*p.x+c*p.z)+(OriginYaw.xyz-EyeShot.xyz);
    localPoint=p+vec3(0.,OriginYaw.y,0.);
    uv=SurfaceUv;pigment=Paint.rgb;
    layer=Material.y+int(round(mode==1||mode==6?SizeLayer.w:Paint.a*255.));
    if(mode==7){
        relativePoint=(Position-vec3(0.,.5,0.))*2.;
        gl_Position=Clip*vec4(relativePoint,1.);
        gl_Position.z=Material.z!=0?0.:-gl_Position.w;
    }else gl_Position=Clip*vec4(relativePoint,1.);
}
