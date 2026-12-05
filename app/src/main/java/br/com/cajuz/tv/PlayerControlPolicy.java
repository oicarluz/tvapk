package br.com.cajuz.tv;
final class PlayerControlPolicy {
 static final long HIDE_MS=4000L;
 static final String[] LABELS={"Áudio","Legendas","Imagem","Fontes","Opções","Voltar"};
 static int step(int current,int direction){return Math.floorMod(current+(direction<0?-1:1),LABELS.length);}
}