"""Original algorithmic instrumental music. No external recordings or samples."""
import numpy as np, wave, subprocess, pathlib, tempfile, sys
out=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/res/raw'
out.mkdir(parents=True,exist_ok=True)
sr=22050
def write(a,name):
    with tempfile.NamedTemporaryFile(suffix='.wav') as tmp:
        with wave.open(tmp.name,'wb') as w:w.setparams((1,2,sr,0,'NONE','not compressed'));w.writeframes((np.clip(a,-1,1)*32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg','-loglevel','error','-y','-i',tmp.name,'-c:a','libvorbis','-q:a','3',str(out/(name+'.ogg'))],check=True)
for i in range(int(sys.argv[1]) if len(sys.argv)>1 else 0,20):
    rng=np.random.default_rng(20261219+i)
    duration=36+2*(i%4)
    signal=np.zeros(sr*duration)
    scale=np.array([0,2,4,7,9,12,14,16])
    root=48+i%5
    def note(midi,at,seconds,volume,style):
        start=int(at*sr); n=min(int(seconds*sr),len(signal)-start)
        if n<=0:return
        t=np.arange(n)/sr; f=440*2**((midi-69)/12)
        attack=np.minimum(1,t/(.16 if style==2 else .025))
        decay=np.exp(-t*(.9 if style==2 else 1.8))
        end=np.minimum(1,(n/sr-t)/.16)
        phase=2*np.pi*f*t
        if style==2: tone=np.sin(phase+.17*np.sin(2*np.pi*4*t))+.15*np.sin(2*phase)
        else: tone=np.sin(phase)+.35*np.sin(2*phase)*np.exp(-2*t)+.14*np.sin(3*phase)*np.exp(-3*t)
        signal[start:start+n]+=volume*tone*attack*decay*end
    base=(i%5)
    for k in range(0,duration-3,4):
        note(root-12+int(scale[(k//4+i)%5]),k,5,.11,0)
    pos=0.5
    while pos<duration-2:
        note(root+int(rng.choice(scale)),pos,2.4,.15,2 if base in (2,4) else 0)
        if rng.random()<.30:note(root+int(rng.choice(scale[:5])),pos+.25,2,.065,0)
        pos+=float(rng.choice([.75,1,1.5,2,2.5]))
    if base==3:
        noise=rng.normal(0,1,len(signal)); signal+=.035*np.convolve(noise,np.ones(10)/10,mode='same')
    echo=int(.31*sr);signal[echo:]+=signal[:-echo]*.19
    signal*=np.minimum(1,np.arange(len(signal))/sr/1.5)*np.minimum(1,np.arange(len(signal))[::-1]/sr/2)
    write(signal,'track%02d'%i)
    s=np.zeros(sr*3)
    for k,m in enumerate([root+12,root+16,root+19]):
        t=np.arange(sr*2)/sr; t=t[:len(s)-int(k*.36*sr)]; f=440*2**((m-69)/12)
        v=.15*np.sin(2*np.pi*f*t)*np.minimum(1,t/.025)*np.exp(-t*2.7)
        start=int(k*.36*sr);s[start:start+len(v)]+=v
    write(s,'signal%02d'%i)
# Two additional original chimes; deterministic, no external samples.
for name,length,base in [('short_chime',.8,784),('bell_chime',2.4,523.25)]:
    t=np.arange(int(sr*length))/sr
    a=sum(.16/(i+1)*np.sin(2*np.pi*base*k*t)*np.exp(-t*(2+i)) for i,k in enumerate([1,2.01,2.83,4.11]))
    a*=np.minimum(1,t/.009)*np.minimum(1,(length-t)/.12)
    write(a,name)
