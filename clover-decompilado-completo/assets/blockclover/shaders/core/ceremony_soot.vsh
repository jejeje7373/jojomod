#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
in vec3 Position; in vec3 Normal; in vec2 Uv; in vec4 Extra; in vec3 Other; in vec3 Next; in vec3 NextNormal;
#define position Position
#define normal Normal
#define uv Uv
#define bands Extra.xyz
#define origin Other
#define grain Extra
#define clock State.x
#define light State.y
#define kind State.z
#define crimson State.w
#define floorY Viewport.x
#define projectionPixels Viewport.y
#define normalMatrix mat3(modelViewMatrix)

         
          
        out vec2 uvP; out vec3 boardSpace; out float id; out float life; out float brightness;
        void main(){
            uvP=position.xy; id=grain.z;
            life=fract(clock*(.24+.19*id)+grain.w);
            float vapor=smoothstep(.0,.28,life)*(1.-smoothstep(.58,1.,life));
            vec3 center=origin;
            float wave=clock*.99+4.*origin.x-6.*origin.y+.5*id;
            center.x+=sin(wave)*(.012+.026*abs(origin.x))+.016*(life-.5)*sign(origin.x);
            center.y+=.019*cos(wave*1.3+grain.w*2.)+(.02+.037*abs(origin.x))*(life-.5);
            center.z+=.019*sin(wave*.83);
            float shape=.89+.10*sin(wave*1.35)+.1*vapor;
            if(kind<.5){
                center.x+=.028*sin(wave);
                center.y+=.035*(life-.5); shape+=.12*life;
            }
            vec2 q=position.xy;
            float a=(id-.5)*1.7+.12*sin(wave);
            mat2 rotate=mat2(cos(a),-sin(a),sin(a),cos(a));
            vec4 eye=modelViewMatrix*vec4(center,1.);
            vec2 offset=rotate*(q*grain.xy)*shape;
            eye.xy+=offset;
            boardSpace=center+vec3(dot(modelViewMatrix[0].xy,offset),dot(modelViewMatrix[1].xy,offset),
                dot(modelViewMatrix[2].xy,offset));
            brightness=kind<.5 ? .55+.45*vapor : (kind<1.5 ? .65+.35*vapor : vapor);
            gl_Position=projectionMatrix*eye;
        }
