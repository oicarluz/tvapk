package br.com.cajuz.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/** User-controlled HOME selection. No package disabling, no background takeover. */
final class SafeLauncher {
    private static final int REQUEST_HOME_ROLE = 0x434A;

    private SafeLauncher(){}

    private static Intent homeIntent(){
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    }

    static boolean isDefault(Activity a){
        try{
            ResolveInfo r=a.getPackageManager().resolveActivity(homeIntent(),PackageManager.MATCH_DEFAULT_ONLY);
            return r!=null&&r.activityInfo!=null&&a.getPackageName().equals(r.activityInfo.packageName);
        }catch(RuntimeException e){return false;}
    }

    static boolean launchSettings(Activity a,String action){
        try{a.startActivity(new Intent(action));return true;}catch(RuntimeException e){return false;}
    }

    static void openHomeSettings(Activity a){
        if(launchSettings(a,Settings.ACTION_HOME_SETTINGS))return;
        if(launchSettings(a,Settings.ACTION_SETTINGS)){
            Toast.makeText(a,"Procure Apps > Apps padrão > App inicial. O nome pode variar.",Toast.LENGTH_LONG).show();
        }else{
            Toast.makeText(a,"Seleção de launcher indisponível neste firmware",Toast.LENGTH_LONG).show();
        }
    }

    private static RoleManager availableHomeRole(Activity a){
        if(Build.VERSION.SDK_INT<Build.VERSION_CODES.Q)return null;
        try{
            RoleManager role=a.getSystemService(RoleManager.class);
            return role!=null&&role.isRoleAvailable(RoleManager.ROLE_HOME)?role:null;
        }catch(RuntimeException e){return null;}
    }

    private static void requestHomeRole(Activity a){
        RoleManager role=availableHomeRole(a);
        if(role!=null){
            try{
                if(!role.isRoleHeld(RoleManager.ROLE_HOME)){
                    a.startActivityForResult(role.createRequestRoleIntent(RoleManager.ROLE_HOME),REQUEST_HOME_ROLE);
                    return;
                }
            }catch(RuntimeException ignored){
                // Some TV firmware advertises a role without providing the selector.
            }
        }
        openHomeSettings(a);
    }

    private static String homeResolution(Activity a){
        try{
            PackageManager pm=a.getPackageManager();
            int flags=PackageManager.MATCH_DEFAULT_ONLY;
            ResolveInfo resolved=pm.resolveActivity(homeIntent(),flags);
            if(resolved==null||resolved.activityInfo==null)return "O Android não informou um destino para a Home.";
            if(a.getPackageName().equals(resolved.activityInfo.packageName))return "A Home do Android aponta para o Cajuz TV.";
            for(ResolveInfo candidate:pm.queryIntentActivities(homeIntent(),flags)){
                if(candidate.activityInfo!=null
                    && resolved.activityInfo.packageName.equals(candidate.activityInfo.packageName)
                    && resolved.activityInfo.name.equals(candidate.activityInfo.name)){
                    return "A Home do Android aponta para outro launcher.";
                }
            }
            return "O Android retornou um seletor ou não permite identificar o launcher.";
        }catch(RuntimeException e){return "Não foi possível consultar a Home neste firmware.";}
    }

    private static void diagnoseHome(Activity a){
        String roleStatus="O seletor oficial de app inicial não foi informado pelo sistema.";
        RoleManager role=availableHomeRole(a);
        if(role!=null){
            try{
                roleStatus=role.isRoleHeld(RoleManager.ROLE_HOME)?"O Android marcou o Cajuz TV como app inicial.":"O Cajuz TV não está marcado como app inicial pelo seletor oficial.";
            }catch(RuntimeException ignored){}
        }
        new AlertDialog.Builder(a).setTitle("Diagnóstico da tela inicial")
            .setMessage(Build.MANUFACTURER+" "+Build.MODEL+" • Android "+Build.VERSION.RELEASE
                +"\n\n"+roleStatus+"\n"+homeResolution(a)
                +"\n\nAperte Home no controle para confirmar. Se abrir outra tela, a TV pode tratar esse botão separadamente.")
            .setPositiveButton("Fechar",null).show();
    }

    static void choose(Activity a){
        new AlertDialog.Builder(a).setTitle("Aplicativo inicial")
          .setItems(new String[]{"Definir Cajuz TV no Android","Abrir configurações do Android","Diagnóstico da tela inicial","Selecionar Cajuz via ADB","Restaurar launcher original / recuperação anterior"},(dialog,i)->{
              if(i==0)requestHomeRole(a);
              else if(i==1)openHomeSettings(a);
              else if(i==2)diagnoseHome(a);
              else if(i==3)new AlertDialog.Builder(a).setTitle("Selecionar Cajuz TV via ADB?")
                  .setMessage("Apenas a preferência HOME será modificada. Se o launcher original não estiver disponível ou houver pacotes desativados por uma versão anterior, a ativação será recusada.")
                  .setNegativeButton("Cancelar",null).setPositiveButton("Continuar",(dd,j)->{HomeMode.request(a,HomeMode.FREE);Toast.makeText(a,"Solicitação iniciada. Autorize a depuração se a TV solicitar.",Toast.LENGTH_LONG).show();}).show();
              else new AlertDialog.Builder(a).setTitle("Voltar ao launcher original")
                  .setItems(new String[]{"Selecionar no Android","Restaurar via ADB"},(dd,j)->{if(j==0)openHomeSettings(a);else new AlertDialog.Builder(a).setTitle("Restaurar launcher original via ADB?").setMessage("A seleção HOME será restaurada. Se uma versão anterior desativou aplicativos, o fluxo legado poderá reativá-los. Listas e favoritos não serão excluídos.").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(q,k)->{HomeMode.request(a,HomeMode.ORIGINAL);Toast.makeText(a,"Recuperação solicitada. Confira o launcher após concluir.",Toast.LENGTH_LONG).show();}).show();}).setNegativeButton("Cancelar",null).show();
          }).setNegativeButton("Fechar",null).show();
    }
    static void network(Activity a){
        if(!launchSettings(a,Settings.ACTION_WIFI_SETTINGS)&&!launchSettings(a,Settings.ACTION_WIRELESS_SETTINGS)&&!launchSettings(a,Settings.ACTION_SETTINGS))
            Toast.makeText(a,"Configurações de rede indisponíveis",Toast.LENGTH_SHORT).show();
    }
}
