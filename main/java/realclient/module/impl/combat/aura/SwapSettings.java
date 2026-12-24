package realclient.module.impl.combat.aura;

public class SwapSettings {
    private boolean stopMovement = true;
    private boolean stopSprint = true;
    private boolean closeInventory = true;
    private int preStopDelayMin, preStopDelayMax = 50;
    private int waitStopDelayMin = 50, waitStopDelayMax = 150;
    private int preSwapDelayMin = 20, preSwapDelayMax = 100;
    private int postSwapDelayMin = 20, postSwapDelayMax = 80;
    private int resumeDelayMin = 50, resumeDelayMax = 150;
    private double velocityThreshold = 0.001;

    public static SwapSettings defaults() { return new SwapSettings(); }
    public static SwapSettings instant() { return new SwapSettings().stopMovement(false).stopSprint(false).preStopDelay(0,0).waitStopDelay(0,0).preSwapDelay(0,0).postSwapDelay(0,0).resumeDelay(0,0); }
    public static SwapSettings instantWithStop() { return new SwapSettings().stopMovement(true).stopSprint(true).preStopDelay(0,0).waitStopDelay(15,30).preSwapDelay(0,5).postSwapDelay(0,5).resumeDelay(10,20); }
    public static SwapSettings legit() { return new SwapSettings().stopMovement(true).stopSprint(true).preStopDelay(0,10).waitStopDelay(40,80).preSwapDelay(15,40).postSwapDelay(15,30).resumeDelay(25,50); }
    public SwapSettings stopMovement(boolean v){stopMovement=v;return this;}
    public SwapSettings stopSprint(boolean v){stopSprint=v;return this;}
    public SwapSettings closeInventory(boolean v){closeInventory=v;return this;}
    public SwapSettings preStopDelay(int a,int b){preStopDelayMin=a;preStopDelayMax=b;return this;}
    public SwapSettings waitStopDelay(int a,int b){waitStopDelayMin=a;waitStopDelayMax=b;return this;}
    public SwapSettings preSwapDelay(int a,int b){preSwapDelayMin=a;preSwapDelayMax=b;return this;}
    public SwapSettings postSwapDelay(int a,int b){postSwapDelayMin=a;postSwapDelayMax=b;return this;}
    public SwapSettings resumeDelay(int a,int b){resumeDelayMin=a;resumeDelayMax=b;return this;}
    public SwapSettings velocityThreshold(double v){velocityThreshold=v;return this;}
    public boolean shouldStopMovement(){return stopMovement;}
    public boolean shouldStopSprint(){return stopSprint;}
    public boolean shouldCloseInventory(){return closeInventory;}
    public double getVelocityThreshold(){return velocityThreshold;}
    public int randomPreStopDelay(){return random(preStopDelayMin,preStopDelayMax);}
    public int randomWaitStopDelay(){return random(waitStopDelayMin,waitStopDelayMax);}
    public int randomPreSwapDelay(){return random(preSwapDelayMin,preSwapDelayMax);}
    public int randomPostSwapDelay(){return random(postSwapDelayMin,postSwapDelayMax);}
    public int randomResumeDelay(){return random(resumeDelayMin,resumeDelayMax);}
    private int random(int min,int max){return min>=max?min:min+(int)(Math.random()*(max-min+1));}
}
