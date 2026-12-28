mod ui;
use gtk::prelude::*;
fn main() -> gtk::glib::ExitCode {
    let app = gtk::Application::builder()
        .application_id("dev.voxtype.linux")
        .build();
    app.connect_activate(|app| {
        if let Some(window) = app.windows().first() {
            window.present();
        } else {
            ui::build(app);
        }
    });
    app.run()
}
