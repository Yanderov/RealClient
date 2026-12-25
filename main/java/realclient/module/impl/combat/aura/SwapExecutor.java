package realclient.module.impl.combat.aura;

import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;

public class SwapExecutor {
    public enum NEWPhase { IDLE, PRE_STOP, STOPPING, WAIT_STOP, PRE_SWAP, SWAPPING, POST_SWAP, RESUMING, FINISHED }
    private NEWPhase phase=NEWPhase.IDLE;
    private final MovementController movement=new MovementController();
    private SwapSettings settings=SwapSettings.defaults();
    private Runnable swapAction,onComplete; private long phaseStartTime; private int currentDelay;
    public void execute(Runnable action,SwapSettings settings){execute(action,settings,null);}
    public void execute(Runnable action,SwapSettings settings,Runnable complete){if(phase!=NEWPhase.IDLE)return;swapAction=action;this.settings=settings!=null?settings:SwapSettings.defaults();onComplete=complete;if(this.settings.shouldStopMovement()){movement.saveState();movement.block();if(this.settings.shouldStopSprint())movement.stopSprint();startPhase(NEWPhase.PRE_STOP,this.settings.randomPreStopDelay());}else startPhase(NEWPhase.SWAPPING,0);}
    public void tick(){if(phase==NEWPhase.IDLE||phase==NEWPhase.FINISHED)return;if(IMinecraft.mc.player==null){reset();return;}if(settings.shouldStopMovement()&&phase!=NEWPhase.RESUMING&&phase!=NEWPhase.FINISHED){movement.block();if(settings.shouldStopSprint())movement.stopSprint();}for(int i=0;i<10&&processPhase();i++);}
    private boolean processPhase(){long elapsed=System.currentTimeMillis()-phaseStartTime;switch(phase){case PRE_STOP->{movement.block();if(settings.shouldStopSprint())movement.stopSprint();if(elapsed>=currentDelay){startPhase(NEWPhase.STOPPING,0);return true;}}case STOPPING->{movement.block();if(settings.shouldStopSprint())movement.stopSprint();startPhase(NEWPhase.WAIT_STOP,settings.randomWaitStopDelay());return currentDelay==0;}case WAIT_STOP->{movement.block();if(settings.shouldStopSprint())movement.stopSprint();if(movement.isPlayerStopped(settings.getVelocityThreshold())||elapsed>=currentDelay){startPhase(NEWPhase.PRE_SWAP,settings.randomPreSwapDelay());return currentDelay==0;}}case PRE_SWAP->{movement.block();if(settings.shouldStopSprint())movement.stopSprint();if(elapsed>=currentDelay){startPhase(NEWPhase.SWAPPING,0);return true;}}case SWAPPING->{movement.block();if(settings.shouldStopSprint())movement.stopSprint();if(swapAction!=null)swapAction.run();startPhase(NEWPhase.POST_SWAP,settings.randomPostSwapDelay());return currentDelay==0;}case POST_SWAP->{movement.block();if(elapsed>=currentDelay){if(settings.shouldCloseInventory()&&IMinecraft.mc.player!=null&&IMinecraft.mc.getNetworkHandler()!=null)IMinecraft.mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(IMinecraft.mc.player.currentScreenHandler.syncId));startPhase(NEWPhase.RESUMING,settings.randomResumeDelay());return currentDelay==0;}}case RESUMING->{if(elapsed>=currentDelay){if(settings.shouldStopMovement())movement.restoreFromCurrent();phase=NEWPhase.FINISHED;if(onComplete!=null)onComplete.run();reset();}}default->{}}return false;}
    private void startPhase(NEWPhase phase,int delay){this.phase=phase;phaseStartTime=System.currentTimeMillis();currentDelay=delay;}
    public void cancel(){if(movement.isBlocked())movement.restoreFromCurrent();reset();}
    public void reset(){phase=NEWPhase.IDLE;swapAction=null;onComplete=null;movement.reset();}
    public boolean isRunning(){return phase!=NEWPhase.IDLE&&phase!=NEWPhase.FINISHED;}
    public boolean isBlocking(){return movement.isBlocked()||(isRunning()&&settings.shouldStopMovement());}
    public NEWPhase getPhase(){return phase;}
}
