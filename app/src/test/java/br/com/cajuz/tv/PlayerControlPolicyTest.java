package br.com.cajuz.tv;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlayerControlPolicyTest {
 @Test public void wrapsBothDirections(){assertEquals(5,PlayerControlPolicy.step(0,-1));assertEquals(0,PlayerControlPolicy.step(5,1));assertEquals(3,PlayerControlPolicy.step(2,1));}
 @Test public void transientControlsHaveTimeout(){assertEquals(4000L,PlayerControlPolicy.HIDE_MS);assertEquals("Áudio",PlayerControlPolicy.LABELS[0]);assertEquals("Voltar",PlayerControlPolicy.LABELS[5]);}
}