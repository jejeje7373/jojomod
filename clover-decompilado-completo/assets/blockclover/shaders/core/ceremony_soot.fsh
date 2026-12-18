#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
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
out vec4 fragColor;

        uniform sampler2D field;   
        in vec2 uvP; in vec3 boardSpace; in float id; in float life; in float brightness;
        float fieldAt(vec2 p){return texture(field,p/32.).r;}
        void main(){
            vec2 uv=uvP;
            float d=length(uv);
            if(d>1.) discard;
            vec2 p=uv*2.6+vec2(id*55.,id*31.-clock*.29);
            float broad=fieldAt(p), mid=fieldAt(2.21*p+vec2(4.1,clock*.21));
            float small=fieldAt(p*5.13+19.7);
            float cloud=.53*broad+.32*mid+.15*small;
            float rimDistance=length(max(abs(boardSpace.xy)-vec2(.28,.395),vec2(0.)));
            // Start within the shared red rim and expose the centre of the
            // visible cover. An empty clearance here would separate the smoke.
            float outside=smoothstep(.007,.090,rimDistance);
            float contour=outside*(1.-smoothstep(.35,.94,d+(cloud-.5)*.74));
            contour*=1.-.66*smoothstep(.30,.55,boardSpace.y)*(1.-smoothstep(.10,.44,abs(boardSpace.x)));
            float density=contour*(.52+.48*cloud);
            if(kind<.5){
                float shade=smoothstep(.1,.9,.60*cloud+.24*(1.-uv.y)+id*.19);
                vec3 haze=mix(vec3(.12,.15,.235),vec3(.48,.51,.61),shade);
                fragColor=vec4(haze,light*brightness*density*.23);
            } else if(kind<1.5){
                float backlight=smoothstep(.28,.83,.6*cloud+.23*id+.22*(1.-abs(uv.y))-.17*uv.x);
                float emberHeat=1.-.82*smoothstep(.12,.58,rimDistance);
                vec3 color=mix(vec3(.024,.022,.047),vec3(.16,.078,.14),cloud*.76);
                color=mix(color,vec3(.68,.018,.093),backlight*backlight*emberHeat*.82);
                float edge=(1.-contour)*smoothstep(.40,.65,mid)*(.38+.62*id);
                color+=vec3(.33,.016,.043)*edge*emberHeat;
                fragColor=vec4(color,min(1.,light)*brightness*contour*(.53+.23*cloud));
            } else {
                float ignition=smoothstep(.16,.79,cloud+.18*id);
                vec3 red=mix(vec3(.57,.001,.065),vec3(1.,.07,.15),ignition);
                fragColor=vec4(red,light*brightness*density*ignition*(.24+.24*id)*(1.-smoothstep(.15,.55,rimDistance)));
            }
        }
