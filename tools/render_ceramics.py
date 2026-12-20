"""Original TeaSensei ceramics. Blender 4.x, headless: blender -b -t 6 --python tools/render_ceramics.py"""
import bpy, math, json, pathlib
from mathutils import Vector
from bpy_extras.object_utils import world_to_camera_view
ROOT=pathlib.Path(__file__).resolve().parents[1]
OUT=ROOT/'app/src/main/res/drawable-nodpi'
OUT.mkdir(exist_ok=True,parents=True)
bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
scene=bpy.context.scene
scene.render.engine='CYCLES';scene.cycles.samples=64;scene.cycles.use_denoising=False
scene.render.resolution_x=900;scene.render.resolution_y=550;scene.render.resolution_percentage=100
scene.render.film_transparent=True
scene.render.image_settings.file_format='PNG';scene.render.image_settings.color_mode='RGBA'
scene.world.color=(0.24,0.24,0.24)
scene.view_settings.view_transform='AgX'
scene.view_settings.look='AgX - Medium High Contrast'
def ceramic(name,base,roughness,noise_scale,bump_strength):
    mat=bpy.data.materials.new(name);mat.use_nodes=True
    n=mat.node_tree.nodes;L=mat.node_tree.links;p=n.get('Principled BSDF')
    p.inputs['Roughness'].default_value=roughness
    p.inputs['Specular IOR Level'].default_value=.30
    noise=n.new('ShaderNodeTexNoise');noise.inputs['Scale'].default_value=7;noise.inputs['Detail'].default_value=4
    ramp=n.new('ShaderNodeValToRGB')
    ramp.color_ramp.elements[0].position=.15;ramp.color_ramp.elements[0].color=(*[x*.72 for x in base],1)
    ramp.color_ramp.elements[1].position=.86;ramp.color_ramp.elements[1].color=(*[x*1.22 for x in base],1)
    L.new(noise.outputs['Fac'],ramp.inputs['Fac']);L.new(ramp.outputs['Color'],p.inputs['Base Color'])
    fine=n.new('ShaderNodeTexNoise');fine.inputs['Scale'].default_value=noise_scale;fine.inputs['Detail'].default_value=3
    bump=n.new('ShaderNodeBump');bump.inputs['Strength'].default_value=bump_strength;bump.inputs['Distance'].default_value=.018
    L.new(fine.outputs['Fac'],bump.inputs['Height']);L.new(bump.outputs['Normal'],p.inputs['Normal'])
    return mat
clay=ceramic('Zisha fired clay',(0.30,.114,.046),.79,155,.22)
inner=ceramic('Clay inside',(0.095,.035,.014),.85,105,.12)
porcelain=ceramic('Warm ivory celadon',(.58,.50,.36),.31,108,.10)
def mesh(name,verts,faces,mat,sub=0):
    m=bpy.data.meshes.new(name);m.from_pydata(verts,[],faces);m.update()
    o=bpy.data.objects.new(name,m);bpy.context.collection.objects.link(o);o.data.materials.append(mat)
    for p in m.polygons:p.use_smooth=True
    if sub:
        mod=o.modifiers.new('Curvature','SUBSURF');mod.levels=sub;mod.render_levels=sub
    return o
def lathe(name,profile,x,mat,sub=2):
    N=96;v=[];f=[]
    for r,z in profile:
        for i in range(N):
            a=2*math.pi*i/N;v.append((x+max(r,.001)*math.cos(a),max(r,.001)*math.sin(a),z))
    for j in range(len(profile)-1):
        for i in range(N):
            k=j*N+i;l=j*N+(i+1)%N;f.append((k,l,l+N,k+N))
    return mesh(name,v,f,mat,sub)
def bezier(points,t):
    a,b,c,d=map(Vector,points)
    return (1-t)**3*a+3*(1-t)**2*t*b+3*(1-t)*t*t*c+t**3*d
def tube(name,points,radius,mat,hollow=False):
    rings=45;N=44;v=[];f=[]
    for j in range(rings):
        t=j/(rings-1);p=bezier(points,t);tan=(bezier(points,min(1,t+.002))-bezier(points,max(0,t-.002))).normalized()
        u=Vector((0,1,0));w=tan.cross(u).normalized();r=radius(t)
        for i in range(N):
            a=2*math.pi*i/N;q=p+r*(u*math.cos(a)+w*math.sin(a));v.append(tuple(q))
    for j in range(rings-1):
        for i in range(N):
            k=j*N+i;l=j*N+(i+1)%N;f.append((k,l,l+N,k+N))
    if hollow:
        # Recessed open rim, real dark interior, no black painted dot.
        p=bezier(points,1);tan=(p-bezier(points,.98)).normalized();u=Vector((0,1,0));w=tan.cross(u).normalized();r=radius(1)
        for depth,rr in [(0,r*.76),(.16,r*.68),(.24,.005)]:
            for i in range(N):
                a=2*math.pi*i/N;v.append(tuple(p-tan*depth+rr*(u*math.cos(a)+w*math.sin(a))))
        for j in range(rings-1,rings+2):
            for i in range(N):
                k=j*N+i;l=j*N+(i+1)%N;f.append((k,l,l+N,k+N))
    o=mesh(name,v,f,mat,1)
    if hollow:
        o.data.materials.append(inner)
        for p in o.data.polygons:
            if p.index>=(rings-1)*N+N:p.material_index=1
    return o
cx=-.75
pot=[]
pot.append(lathe('Hand-thrown body',[(.0,.13),(.36,.13),(.53,.14),(.63,.20),(.76,.32),(.84,.49),(.86,.67),(.82,.83),(.72,.99),(.57,1.09),(.43,1.12),(.39,1.10),(.32,1.08),(.0,1.08)],cx,clay))
pot.append(lathe('Raised foot ring',[(0,.045),(.37,.045),(.45,.06),(.46,.13),(.42,.17),(.0,.17)],cx,clay))
pot.append(tube('Rounded handle',[(cx-.69,0,.88),(cx-1.44,0,1.35),(cx-1.48,0,.27),(cx-.73,0,.30)],lambda t:.11+.02*math.sin(math.pi*t),clay))
spout_end=(.77,0,1.19)
pot.append(tube('Curved open spout',[(cx+.58,0,.53),(cx+1.00,0,.55),(cx+1.06,0,1.12),spout_end],lambda t:.234*(1-t)**1.4+.081,clay,True))
lid=[]
lid.append(lathe('Fitted arched lid',[(0,1.105),(.22,1.105),(.43,1.11),(.46,1.14),(.43,1.18),(.36,1.23),(.22,1.28),(.10,1.29),(0,1.29)],cx,clay))
lid.append(lathe('Lid knob',[(0,1.27),(.075,1.27),(.08,1.31),(.13,1.34),(.145,1.39),(.12,1.44),(.07,1.46),(0,1.46)],cx,clay))
cupx=1.36
cup=[]
# Closed profile, hollow interior with shaped bottom and rolled lip.
cup.append(lathe('Porcelain tasting cup',[(0,.055),(.20,.055),(.25,.07),(.26,.12),(.31,.17),(.38,.25),(.44,.38),(.455,.49),(.45,.515),(.421,.519),(.402,.48),(.375,.36),(.31,.245),(.22,.17),(0,.155)],cupx,porcelain))
def area(name,location,energy,color,size,target):
    l=bpy.data.lights.new(name,'AREA');l.energy=energy;l.color=color;l.shape='DISK';l.size=size
    o=bpy.data.objects.new(name,l);bpy.context.collection.objects.link(o);o.location=location;o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler()
area('Window',(-3.2,-4.5,6.2),650,(1,.88,.72),4.5,(0,0,.6))
area('Fill',(4,-2,3.8),150,(.79,.88,1),3.7,(0,0,.7))
area('Soft rim',(0,3.4,4.6),430,(1,.83,.66),3.0,(0,0,.65))
bpy.ops.object.camera_add(location=(0,-8,3.9))
cam=bpy.context.object;cam.rotation_euler=(Vector((0,0,.75))-cam.location).to_track_quat('-Z','Y').to_euler();cam.data.type='ORTHO';cam.data.ortho_scale=4.7;scene.camera=cam
bpy.context.view_layer.update()
def coords(p):
    q=world_to_camera_view(scene,cam,Vector(p));return [round(q.x*360,2),round((1-q.y)*220,2)]
print('ANCHORS',json.dumps({'pivot':coords((cx,0,.62)),'tip':coords(spout_end),'lid':coords((cx,0,1.35)),'cupSurface':coords((cupx,0,.445)),'cupBottom':coords((cupx,0,.22)),'cupLeft':coords((cupx-.39,0,.445)),'cupFar':coords((cupx,.39,.445)),'cupNear':coords((cupx,-.39,.445)),'potFoot':coords((cx,0,.05)),'cupFoot':coords((cupx,0,.05))}))
allparts=pot+lid+cup
for name,parts in [('clay_body',pot),('clay_lid',lid),('ivory_cup',cup)]:
    for o in allparts:o.hide_render=o not in parts
    scene.render.filepath=str(OUT/(name+'.png'));bpy.ops.render.render(write_still=True)
print('COMPLETE')
